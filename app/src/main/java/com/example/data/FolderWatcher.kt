package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.CareerVaultApp
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

object VaultNotificationHelper {
    const val CHANNEL_ID = "vault_suggestions"
    const val ACTION_APPROVE = "com.example.ACTION_APPROVE_SUGGESTION"
    const val ACTION_IGNORE = "com.example.ACTION_IGNORE_SUGGESTION"
    const val EXTRA_SUGGESTION_ID = "extra_suggestion_id"
    const val EXTRA_USER_ID = "extra_user_id"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Detected Document Suggestions",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Asks for your confirmation before adding detected documents to Career Vault."
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    fun showSuggestionNotification(
        context: Context,
        suggestion: SuggestedDocument,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notifId = suggestion.id.hashCode()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val approveIntent = Intent(context, DocumentSuggestionReceiver::class.java).apply {
            action = ACTION_APPROVE
            putExtra(EXTRA_SUGGESTION_ID, suggestion.id)
            putExtra(EXTRA_USER_ID, suggestion.userId)
        }
        val approvePending = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            approveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val ignoreIntent = Intent(context, DocumentSuggestionReceiver::class.java).apply {
            action = ACTION_IGNORE
            putExtra(EXTRA_SUGGESTION_ID, suggestion.id)
            putExtra(EXTRA_USER_ID, suggestion.userId)
        }
        val ignorePending = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            ignoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vault)
            .setContentTitle("New ${suggestion.detectedCategory.displayLabel} found")
            .setContentText("Add \"${suggestion.suggestedTitle}\" (${suggestion.fileName}) to Career Vault?")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "On-device scan detected a possible ${suggestion.detectedCategory.displayLabel}: ${suggestion.fileName}. Tap Approve to store it privately in Career Vault."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .addAction(0, "Approve", approvePending)
            .addAction(0, "Ignore", ignorePending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (e: SecurityException) {
            Log.w("VaultNotify", "POST_NOTIFICATIONS denied", e)
        }
    }

    fun cancelNotification(context: Context, suggestionId: String) {
        NotificationManagerCompat.from(context).cancel(suggestionId.hashCode())
    }
}

class DocumentSuggestionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val suggestionId = intent.getStringExtra(VaultNotificationHelper.EXTRA_SUGGESTION_ID) ?: return
        val userId = intent.getStringExtra(VaultNotificationHelper.EXTRA_USER_ID) ?: return
        val app = context.applicationContext as? CareerVaultApp ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                VaultNotificationHelper.cancelNotification(context, suggestionId)
                when (intent.action) {
                    VaultNotificationHelper.ACTION_APPROVE -> {
                        app.container.vaultRepository.approveSuggestionById(userId, suggestionId)
                    }
                    VaultNotificationHelper.ACTION_IGNORE -> {
                        app.container.vaultRepository.ignoreSuggestion(userId, suggestionId)
                    }
                }
            } catch (e: Exception) {
                Log.w("SuggestionReceiver", "Action failed: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class FolderScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CareerVaultApp ?: return Result.failure()
        val security = app.container.pinSecurity
        val treeUriString = security.getWatchFolderUri() ?: return Result.success()
        val userId = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        } ?: return Result.success()

        return try {
            val found = scanAuthorizedFolder(
                context = applicationContext,
                userId = userId,
                treeUri = Uri.parse(treeUriString),
                repo = app.container.vaultRepository,
            )
            security.setLastFolderScanMillis(System.currentTimeMillis())
            found.forEach { suggestion ->
                VaultNotificationHelper.showSuggestionNotification(applicationContext, suggestion)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Folder scan error: ${e.message}", e)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "FolderScanWorker"
        private const val WORK_NAME = "career_vault_folder_scan"

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<FolderScanWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req,
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }

        suspend fun scanAuthorizedFolder(
            context: Context,
            userId: String,
            treeUri: Uri,
            repo: VaultRepository,
        ): List<SuggestedDocument> {
            val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
            val knownUris = repo.getKnownDocumentAndSuggestionUris(userId)
            val created = mutableListOf<SuggestedDocument>()

            val files = tree.listFiles()
                .filter { it.isFile }
                .sortedByDescending { it.lastModified() }
                .take(40)

            for (file in files) {
                val uri = file.uri
                val uriStr = uri.toString()
                if (uriStr in knownUris) continue

                val fileName = file.name ?: continue
                val mime = file.type ?: "application/octet-stream"
                val supported = mime.startsWith("image/") ||
                    mime == "application/pdf" ||
                    mime.contains("word") ||
                    fileName.lowercase().endsWith(".pdf")

                if (!supported) continue

                // Run 100% on-device AI analysis (zero cloud upload!)
                val analysis = repo.documentAi.analyzeUriQuick(
                    uri = uri,
                    fileName = fileName,
                    mimeType = mime,
                )

                // Suggest files classified as real career/ID documents or PDFs.
                val looksLikeCareerDoc = analysis.category != DocumentCategory.OTHER ||
                    mime == "application/pdf" ||
                    fileName.lowercase().endsWith(".pdf")

                if (!looksLikeCareerDoc) continue

                val suggestion = SuggestedDocument(
                    id = "sug_${UUID.randomUUID().toString().replace("-", "").take(20)}",
                    userId = userId,
                    sourceUri = uriStr.take(600),
                    fileName = fileName.take(200),
                    mimeType = mime.take(120),
                    fileSizeBytes = file.length().coerceAtLeast(0L),
                    detectedCategory = analysis.category,
                    suggestedTitle = analysis.suggestedTitle.take(120),
                    confidence = analysis.confidence,
                    detectedIssuer = analysis.issuer?.take(120),
                    state = SuggestionState.PENDING,
                    foundAtMillis = System.currentTimeMillis(),
                )
                repo.saveSuggestion(suggestion)
                created.add(suggestion)
                if (created.size >= 5) break
            }
            return created
        }
    }
}
