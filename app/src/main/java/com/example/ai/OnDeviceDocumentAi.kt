package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.AiAnalysisResult
import com.example.data.DocumentCategory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 100% On-Device Document Intelligence & OCR engine.
 * NEVER sends images, PDFs, OCR text, or ID numbers to any cloud server.
 */
class OnDeviceDocumentAi(private val context: Context) {
    private val appContext = context.applicationContext
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun analyzeLocalFile(
        localFilePath: String?,
        fileName: String,
        mimeType: String,
    ): AiAnalysisResult = withContext(Dispatchers.IO) {
        val extracted = try {
            if (!localFilePath.isNullOrBlank()) {
                val file = File(localFilePath)
                if (file.exists()) {
                    when {
                        mimeType.startsWith("image/") -> runOcrOnImageFile(file)
                        mimeType == "application/pdf" || fileName.lowercase().endsWith(".pdf") ->
                            runOcrOnPdfFirstPage(file)
                        mimeType.startsWith("text/") -> file.readText().take(4000)
                        else -> ""
                    }
                } else ""
            } else ""
        } catch (e: Exception) {
            Log.w(TAG, "On-device OCR skipped for $fileName: ${e.message}")
            ""
        }

        classify(fileName = fileName, mimeType = mimeType, ocrText = extracted)
    }

    suspend fun analyzeUriQuick(
        uri: Uri,
        fileName: String,
        mimeType: String,
    ): AiAnalysisResult = withContext(Dispatchers.IO) {
        val extracted = try {
            if (mimeType.startsWith("image/")) {
                val image = InputImage.fromFilePath(appContext, uri)
                recognizer.process(image).await().text.take(3000)
            } else ""
        } catch (e: Exception) {
            Log.w(TAG, "Quick URI OCR skipped: ${e.message}")
            ""
        }
        classify(fileName = fileName, mimeType = mimeType, ocrText = extracted)
    }

    fun classify(
        fileName: String,
        mimeType: String,
        ocrText: String,
    ): AiAnalysisResult {
        val combined = "$fileName\n$ocrText".lowercase()
        val rawUpper = ocrText.uppercase()

        val scores = mutableMapOf<DocumentCategory, Float>()
        fun addScore(cat: DocumentCategory, weight: Float) {
            scores[cat] = (scores[cat] ?: 0f) + weight
        }

        // Aadhaar Card signals
        if (combined.contains("aadhaar") || combined.contains("aadhar") || combined.contains("uidai")) addScore(DocumentCategory.AADHAAR, 5f)
        if (combined.contains("unique identification")) addScore(DocumentCategory.AADHAAR, 4f)
        if (combined.contains("mera aadhaar") || combined.contains("government of india") && AADHAAR_REGEX.containsMatchIn(ocrText)) {
            addScore(DocumentCategory.AADHAAR, 4f)
        }
        if (AADHAAR_REGEX.containsMatchIn(ocrText)) addScore(DocumentCategory.AADHAAR, 3f)

        // PAN Card signals
        if (combined.contains("income tax department")) addScore(DocumentCategory.PAN_CARD, 5f)
        if (combined.contains("permanent account number")) addScore(DocumentCategory.PAN_CARD, 5f)
        if (combined.contains("pancard") || Regex("\\bpan\\b").containsMatchIn(combined)) addScore(DocumentCategory.PAN_CARD, 3f)
        if (PAN_REGEX.containsMatchIn(rawUpper)) addScore(DocumentCategory.PAN_CARD, 4.5f)

        // Marksheet signals
        if (combined.contains("marksheet") || combined.contains("mark sheet") || combined.contains("statement of marks")) addScore(DocumentCategory.MARKSHEET, 5f)
        if (combined.contains("cgpa") || combined.contains("sgpa") || combined.contains("grade card")) addScore(DocumentCategory.MARKSHEET, 3.5f)
        if (combined.contains("cbse") || combined.contains("icse") || combined.contains("board of secondary") || combined.contains("roll no")) addScore(DocumentCategory.MARKSHEET, 3f)
        if (combined.contains("semester") || combined.contains("percentage") || combined.contains("10th") || combined.contains("12th")) addScore(DocumentCategory.MARKSHEET, 2f)

        // Passport signals
        if (combined.contains("passport") || combined.contains("republic of india") && combined.contains("nationality")) addScore(DocumentCategory.PASSPORT, 5f)

        // Other ID proofs
        if (combined.contains("driving licence") || combined.contains("driving license") || combined.contains("voter") || combined.contains("election commission")) {
            addScore(DocumentCategory.ID_PROOF, 4.5f)
        }

        // Resume signals
        if (combined.contains("resume") || combined.contains("curriculum vitae") || Regex("\\bcv\\b").containsMatchIn(combined)) addScore(DocumentCategory.RESUME, 4f)
        if (combined.contains("work experience") || combined.contains("education") && combined.contains("skills")) addScore(DocumentCategory.RESUME, 3f)

        // Certificate signals
        if (combined.contains("certificate") || combined.contains("certified") || combined.contains("diploma") || combined.contains("badge") || combined.contains("awarded to")) {
            addScore(DocumentCategory.CERTIFICATE, 3.8f)
        }

        // Offer Letter signals
        if (combined.contains("offer letter") || combined.contains("appointment letter") || combined.contains("compensation") || combined.contains("ctc")) {
            addScore(DocumentCategory.OFFER_LETTER, 4.2f)
        }

        // Cover Letter signals
        if (combined.contains("cover letter") || combined.contains("dear hiring manager")) addScore(DocumentCategory.COVER_LETTER, 4f)

        // Transcript signals
        if (combined.contains("transcript") || combined.contains("official academic record")) addScore(DocumentCategory.TRANSCRIPT, 4f)

        // Portfolio signals
        if (combined.contains("portfolio") || combined.contains("case study") || combined.contains("behance")) addScore(DocumentCategory.PORTFOLIO, 3.5f)

        val best = scores.maxByOrNull { it.value }
        val chosenCategory = if (best != null && best.value >= 2f) {
            best.key
        } else if (mimeType.startsWith("image/") && fileName.lowercase().contains("doc")) {
            DocumentCategory.ID_PROOF
        } else {
            DocumentCategory.OTHER
        }
        val confidence = if (best == null) 0.15f else (best.value / 8f).coerceIn(0.25f, 0.99f)

        val issuer = detectIssuer(chosenCategory, combined)
        val maskedNumber = extractMaskedNumber(chosenCategory, ocrText)
        val suggestedTitle = buildSuggestedTitle(chosenCategory, fileName, issuer)
        val tags = buildSuggestedTags(chosenCategory, combined)
        val extractedDate = ISO_DATE_REGEX.find(ocrText)?.value
            ?: SLASH_DATE_REGEX.find(ocrText)?.value?.let { normalizeDate(it) }

        return AiAnalysisResult(
            category = chosenCategory,
            confidence = confidence,
            suggestedTitle = suggestedTitle,
            issuer = issuer,
            maskedNumber = maskedNumber,
            extractedText = ocrText.take(4000),
            tags = tags,
            issuedDate = extractedDate,
        )
    }

    private suspend fun runOcrOnImageFile(file: File): String {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val maxDim = 1600
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return ""
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image).await().text.take(4000)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun runOcrOnPdfFirstPage(file: File): String {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return pfd.use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            renderer.use { r ->
                if (r.pageCount <= 0) return ""
                val page = r.openPage(0)
                page.use { p ->
                    val width = (p.width * 1.5f).toInt().coerceIn(400, 1600)
                    val height = (p.height * 1.5f).toInt().coerceIn(400, 2200)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val image = InputImage.fromBitmap(bitmap, 0)
                        recognizer.process(image).await().text.take(4000)
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    private fun detectIssuer(category: DocumentCategory, combinedLower: String): String? = when (category) {
        DocumentCategory.AADHAAR -> "UIDAI (Govt. of India)"
        DocumentCategory.PAN_CARD -> "Income Tax Department"
        DocumentCategory.PASSPORT -> "Passport Seva (India)"
        DocumentCategory.MARKSHEET -> when {
            combinedLower.contains("cbse") -> "CBSE"
            combinedLower.contains("icse") -> "ICSE"
            combinedLower.contains("rbse") -> "RBSE"
            combinedLower.contains("university") -> "University"
            else -> "Education Board"
        }
        DocumentCategory.CERTIFICATE -> when {
            combinedLower.contains("google") -> "Google"
            combinedLower.contains("aws") || combinedLower.contains("amazon") -> "Amazon Web Services"
            combinedLower.contains("microsoft") -> "Microsoft"
            combinedLower.contains("coursera") -> "Coursera"
            combinedLower.contains("udemy") -> "Udemy"
            else -> null
        }
        else -> null
    }

    private fun extractMaskedNumber(category: DocumentCategory, ocrText: String): String? {
        return when (category) {
            DocumentCategory.AADHAAR -> {
                val match = AADHAAR_REGEX.find(ocrText)?.value?.replace(Regex("\\s+"), "")
                if (match != null && match.length == 12) "XXXX-XXXX-${match.takeLast(4)}" else null
            }
            DocumentCategory.PAN_CARD -> {
                val match = PAN_REGEX.find(ocrText.uppercase())?.value
                if (match != null && match.length == 10) "${match.take(2)}XXXX${match.takeLast(4)}" else null
            }
            else -> null
        }
    }

    private fun buildSuggestedTitle(
        category: DocumentCategory,
        fileName: String,
        issuer: String?,
    ): String {
        val base = fileName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        val isGeneric = base.length <= 4 || base.lowercase().startsWith("img") || base.lowercase().startsWith("scan") || base.lowercase().startsWith("doc")
        return when {
            !isGeneric -> base.take(120)
            category == DocumentCategory.AADHAAR -> "Aadhaar Card"
            category == DocumentCategory.PAN_CARD -> "PAN Card"
            category == DocumentCategory.MARKSHEET -> if (issuer != null) "$issuer Marksheet" else "Marksheet"
            category == DocumentCategory.PASSPORT -> "Passport"
            category == DocumentCategory.CERTIFICATE -> if (issuer != null) "$issuer Certificate" else "Certificate"
            category == DocumentCategory.RESUME -> "Resume"
            else -> base.ifBlank { category.displayLabel }.take(120)
        }
    }

    private fun buildSuggestedTags(category: DocumentCategory, combinedLower: String): List<String> {
        val tags = mutableListOf<String>()
        tags.add(category.displayLabel.lowercase().replace(" ", "-"))
        if (combinedLower.contains("10th")) tags.add("10th")
        if (combinedLower.contains("12th")) tags.add("12th")
        if (combinedLower.contains("btech") || combinedLower.contains("b.tech")) tags.add("btech")
        if (combinedLower.contains("kotlin") || combinedLower.contains("android")) tags.add("android")
        if (combinedLower.contains("python")) tags.add("python")
        if (combinedLower.contains("aws")) tags.add("aws")
        if (combinedLower.contains("google")) tags.add("google")
        return tags.distinct().take(6)
    }

    private fun normalizeDate(raw: String): String? {
        val parts = raw.split("/", "-")
        if (parts.size != 3) return null
        val d = parts[0].padStart(2, '0')
        val m = parts[1].padStart(2, '0')
        val y = if (parts[2].length == 2) "20${parts[2]}" else parts[2]
        return "$y-$m-$d"
    }

    private companion object {
        const val TAG = "OnDeviceDocumentAi"
        val AADHAAR_REGEX = Regex("\\b[2-9]\\d{3}\\s?\\d{4}\\s?\\d{4}\\b")
        val PAN_REGEX = Regex("\\b[A-Z]{5}\\d{4}[A-Z]\\b")
        val ISO_DATE_REGEX = Regex("\\b(19|20)\\d{2}-\\d{2}-\\d{2}\\b")
        val SLASH_DATE_REGEX = Regex("\\b\\d{2}/\\d{2}/(19|20)\\d{2}\\b")
    }
}
