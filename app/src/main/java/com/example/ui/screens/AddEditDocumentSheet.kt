package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CredentialStatus
import com.example.data.DocumentCategory
import com.example.data.VaultDraft
import com.example.data.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditDocumentSheet(
    initialDraft: VaultDraft,
    isEditing: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (VaultDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(initialDraft) { mutableStateOf(initialDraft.title) }
    var category by remember(initialDraft) { mutableStateOf(initialDraft.category) }
    var issuer by remember(initialDraft) { mutableStateOf(initialDraft.issuer) }
    var tagsInput by remember(initialDraft) { mutableStateOf(initialDraft.tagsInput) }
    var notes by remember(initialDraft) { mutableStateOf(initialDraft.notes) }
    var issuedDate by remember(initialDraft) { mutableStateOf(initialDraft.issuedDate) }
    var expiryDate by remember(initialDraft) { mutableStateOf(initialDraft.expiryDate) }
    var status by remember(initialDraft) { mutableStateOf(initialDraft.credentialStatus) }
    var pinned by remember(initialDraft) { mutableStateOf(initialDraft.pinned) }
    var titleError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isEditing) "Edit Document Details" else "Save to Career Vault",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (!isEditing && initialDraft.aiConfidence > 0.25f) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        val pct = (initialDraft.aiConfidence * 100).toInt().coerceIn(30, 99)
                        Text(
                            text = "On-Device AI detected: ${initialDraft.category.displayLabel} ($pct% match · Zero cloud upload)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = initialDraft.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            append(initialDraft.mimeType)
                            append(" · ")
                            append(formatFileSize(initialDraft.fileSizeBytes))
                            if (!initialDraft.maskedNumber.isNullOrBlank()) {
                                append(" · ")
                                append(initialDraft.maskedNumber)
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(120)
                    titleError = null
                },
                label = { Text("Document Title *") },
                isError = titleError != null,
                supportingText = { Text(titleError ?: "${title.length}/120") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_title_input"),
            )

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                items(DocumentCategory.entries) { item ->
                    FilterChip(
                        selected = category == item,
                        onClick = { category = item },
                        label = { Text(item.displayLabel) },
                        modifier = Modifier.testTag("draft_cat_${item.name.lowercase()}"),
                    )
                }
            }

            OutlinedTextField(
                value = issuer,
                onValueChange = { issuer = it.take(120) },
                label = { Text("Issuer / Company / Board") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_issuer_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = issuedDate,
                    onValueChange = { issuedDate = it.take(32) },
                    label = { Text("Issued Date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = expiryDate,
                    onValueChange = { expiryDate = it.take(32) },
                    label = { Text("Expiry Date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = "Credential Status",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CredentialStatus.entries) { item ->
                    FilterChip(
                        selected = status == item,
                        onClick = { status = item },
                        label = { Text(item.displayLabel) },
                    )
                }
            }

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it.take(200) },
                label = { Text("Tags (comma separated, max 10)") },
                placeholder = { Text("aadhaar, 10th, kotlin") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(1000) },
                label = { Text("Notes (optional)") },
                minLines = 2,
                maxLines = 4,
                supportingText = { Text("${notes.length}/1000") },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Pin to Quick Access", style = MaterialTheme.typography.bodyLarge)
                }
                Switch(
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                    modifier = Modifier.testTag("doc_pin_switch"),
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (title.trim().isEmpty()) {
                            titleError = "Please enter a title"
                            return@Button
                        }
                        onSave(
                            initialDraft.copy(
                                title = title.trim(),
                                category = category,
                                issuer = issuer.trim(),
                                tagsInput = tagsInput,
                                notes = notes.trim(),
                                issuedDate = issuedDate.trim(),
                                expiryDate = expiryDate.trim(),
                                credentialStatus = status,
                                pinned = pinned,
                            )
                        )
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_document_button"),
                ) {
                    Text(if (isSaving) "Saving…" else stringResource(R.string.action_save))
                }
            }
        }
    }
}
