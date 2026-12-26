package com.example.ai

import com.example.data.ChatMessage
import com.example.data.CredentialStatus
import com.example.data.DocumentCategory
import com.example.data.VaultDocument
import com.example.data.formatFileSize
import java.util.UUID

/**
 * 100% Offline, On-Device Conversational Assistant for Career Vault.
 * Searches ONLY local Room document metadata & on-device OCR text — zero cloud calls.
 */
class LocalVaultAssistant {

    fun answerQuery(
        question: String,
        documents: List<VaultDocument>,
    ): ChatMessage {
        val q = question.trim().lowercase()
        if (documents.isEmpty()) {
            return botReply(
                "Abhi aapke vault mein koi document save nahi hai. Niche Vault tab mein '+' dabakar Aadhaar, PAN, Marksheet ya Resume add karein — phir main turant unse related sawalon ke jawab offline de sakta hoon!"
            )
        }

        // 1. Summary / Count / Storage queries
        if (hasAny(q, "kitne", "how many", "summary", "total", "storage", "size", "status", "list all", "sabhi")) {
            val grouped = documents.groupBy { it.category }
                .entries
                .sortedByDescending { it.value.size }
                .joinToString("\n") { "• ${it.key.displayLabel}: ${it.value.size}" }
            val totalSize = formatFileSize(documents.sumOf { it.fileSizeBytes })
            val expiring = documents.count {
                it.credentialStatus == CredentialStatus.EXPIRING_SOON || it.credentialStatus == CredentialStatus.EXPIRED
            }
            return botReply(
                "Aapke private vault mein total ${documents.size} documents hain ($totalSize offline cached):\n$grouped\n\nExpiring / Expired: $expiring.\nSab kuch local Room DB mein safe hai."
            )
        }

        // 2. Expiring / Renewal queries
        if (hasAny(q, "expir", "renew", "khatam", "valid", "due")) {
            val expiring = documents.filter {
                it.credentialStatus == CredentialStatus.EXPIRING_SOON ||
                    it.credentialStatus == CredentialStatus.EXPIRED ||
                    !it.expiryDate.isNullOrBlank()
            }
            return if (expiring.isEmpty()) {
                botReply("Abhi koi bhi document Expiring Soon ya Expired mark nahi hai. Sab active dikh rahe hain!")
            } else {
                val lines = expiring.take(6).joinToString("\n") { doc ->
                    val exp = doc.expiryDate?.let { " (Exp: $it)" } ?: ""
                    "• ${doc.title} — ${doc.credentialStatus.displayLabel}$exp"
                }
                botReply("Ye credentials expiry/renewal tracking mein hain:\n$lines", expiring.take(4).map { it.id })
            }
        }

        // 3. Missing essentials checklist
        if (hasAny(q, "missing", "kya nahi", "kya add", "checklist", "complete", "baki")) {
            val essentials = listOf(
                DocumentCategory.AADHAAR,
                DocumentCategory.PAN_CARD,
                DocumentCategory.MARKSHEET,
                DocumentCategory.RESUME,
                DocumentCategory.CERTIFICATE,
            )
            val presentCats = documents.map { it.category }.toSet()
            val missing = essentials.filter { it !in presentCats }
            return if (missing.isEmpty()) {
                botReply("Awesome! Aapke vault mein saare core documents (Aadhaar, PAN, Marksheet, Resume, Certificate) available hain.")
            } else {
                val names = missing.joinToString("\n") { "• ${it.displayLabel}" }
                botReply("Aapke vault mein ye important documents abhi add karna baaki hai:\n$names\n\nAdd Document tap karke ya Watch Folder connect karke jaldi import kar sakte ho.")
            }
        }

        // 4. Direct category intents (Aadhaar, PAN, Marksheet, Passport, Resume, Certificate, Offer Letter)
        val categoryHint = when {
            hasAny(q, "aadhar", "aadhaar", "uidai") -> DocumentCategory.AADHAAR
            hasAny(q, "pan card", "pancard") || Regex("\\bpan\\b").containsMatchIn(q) -> DocumentCategory.PAN_CARD
            hasAny(q, "marksheet", "mark sheet", "result", "cgpa", "sgpa", "percentage", "10th", "12th") -> DocumentCategory.MARKSHEET
            hasAny(q, "passport") -> DocumentCategory.PASSPORT
            hasAny(q, "resume", "cv", "biodata") -> DocumentCategory.RESUME
            hasAny(q, "certificate", "cert", "diploma", "course") -> DocumentCategory.CERTIFICATE
            hasAny(q, "offer", "salary", "ctc", "joining") -> DocumentCategory.OFFER_LETTER
            hasAny(q, "transcript") -> DocumentCategory.TRANSCRIPT
            hasAny(q, "license", "licence", "voter", "id proof") -> DocumentCategory.ID_PROOF
            else -> null
        }

        if (categoryHint != null) {
            val matches = documents.filter { it.category == categoryHint }
            if (matches.isNotEmpty()) {
                val details = matches.take(3).joinToString("\n\n") { doc ->
                    buildDocSummary(doc, q)
                }
                return botReply(
                    "Mujhe aapke local vault mein ${matches.size} ${categoryHint.displayLabel} mila:\n\n$details\n\n(Ye answer 100% offline generate hua hai — koi data cloud pe nahi gaya.)",
                    matches.take(3).map { it.id },
                )
            }
        }

        // 5. General local full-text & OCR snippet search
        val tokens = q.split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }

        if (tokens.isEmpty()) {
            return botReply(
                "Main aapke local documents ke baare mein offline help kar sakta hoon! Try poochhna:\n• \"Mera Aadhaar card dikhao\"\n• \"PAN details batao\"\n• \"Marksheet ka CGPA/percentage?\"\n• \"Kitne documents hain?\"\n• \"Kya missing hai?\""
            )
        }

        val scored = documents.map { doc ->
            var score = 0
            val titleLower = doc.title.lowercase()
            val catLower = doc.category.displayLabel.lowercase()
            val issuerLower = doc.issuer.orEmpty().lowercase()
            val notesLower = doc.notes.orEmpty().lowercase()
            val tagsLower = doc.tags.joinToString(" ").lowercase()
            val ocrLower = doc.ocrText.orEmpty().lowercase()

            for (t in tokens) {
                if (titleLower.contains(t)) score += 6
                if (catLower.contains(t)) score += 5
                if (issuerLower.contains(t)) score += 4
                if (tagsLower.contains(t)) score += 4
                if (notesLower.contains(t)) score += 3
                if (ocrLower.contains(t)) score += 2
            }
            doc to score
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(3)

        if (scored.isEmpty()) {
            return botReply(
                "Mujhe \"$question\" se match karta hua koi local document ya OCR text nahi mila. Tip: Document ke Edit screen mein notes/tags add karo ya clear scan upload karo."
            )
        }

        val replyBody = scored.joinToString("\n\n") { (doc, _) ->
            buildDocSummary(doc, q)
        }
        return botReply(
            "Local vault search ke hisab se sabse relevant matches:\n\n$replyBody",
            scored.map { it.first.id },
        )
    }

    private fun buildDocSummary(doc: VaultDocument, query: String): String = buildString {
        append("• ${doc.title} (${doc.category.displayLabel})")
        if (!doc.issuer.isNullOrBlank()) append("\n  Issuer: ${doc.issuer}")
        if (!doc.maskedNumber.isNullOrBlank()) append("\n  ID (Masked): ${doc.maskedNumber}")
        if (!doc.issuedDate.isNullOrBlank()) append("\n  Issued: ${doc.issuedDate}")
        if (!doc.expiryDate.isNullOrBlank()) append("\n  Expires: ${doc.expiryDate}")
        if (!doc.notes.isNullOrBlank()) append("\n  Notes: ${doc.notes.take(120)}")

        val ocr = doc.ocrText
        if (!ocr.isNullOrBlank()) {
            val snippet = findBestOcrSnippet(ocr, query)
            if (snippet != null) {
                append("\n  OCR Match: \"$snippet\"")
            }
        }
    }

    private fun findBestOcrSnippet(ocrText: String, query: String): String? {
        val tokens = query.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 && it !in STOP_WORDS }
        val lines = ocrText.lines().map { it.trim() }.filter { it.length >= 4 }
        val matched = lines.firstOrNull { line ->
            val lower = line.lowercase()
            tokens.any { lower.contains(it) } ||
                lower.contains("cgpa") || lower.contains("sgpa") || lower.contains("%")
        }
        return (matched ?: lines.firstOrNull())?.take(110)
    }

    private fun hasAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }

    private fun botReply(text: String, matchedIds: List<String> = emptyList()) = ChatMessage(
        id = "bot_${UUID.randomUUID()}",
        isUser = false,
        text = text,
        matchedDocumentIds = matchedIds,
    )

    private companion object {
        val STOP_WORDS = setOf(
            "the", "and", "for", "with", "mera", "mere", "meri", "kya", "hai", "hain",
            "kahan", "dikhao", "batao", "show", "find", "give", "about", "what", "where",
            "please", "kar", "karo", "ka", "ki", "ke", "se", "in", "on", "my", "is", "me",
        )
    }
}
