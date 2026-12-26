package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DocumentCategory
import com.example.data.SuggestedDocument
import com.example.data.VaultDocument
import com.example.ui.GlobalSyncStatus
import com.example.ui.VaultUiSummary
import com.example.ui.components.CategoryFilterRow
import com.example.ui.components.DocumentCard
import com.example.ui.components.EmptyVaultState
import com.example.ui.components.VaultHeroCard

@Composable
fun VaultHomeScreen(
    ownerName: String,
    documents: List<VaultDocument>,
    allDocumentsCount: Int,
    pendingSuggestions: List<SuggestedDocument>,
    summary: VaultUiSummary,
    syncStatus: GlobalSyncStatus,
    isAnalyzing: Boolean,
    searchQuery: String,
    selectedCategory: DocumentCategory?,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (DocumentCategory?) -> Unit,
    onSyncClick: () -> Unit,
    onScanFolderClick: () -> Unit,
    onApproveSuggestion: (SuggestedDocument) -> Unit,
    onIgnoreSuggestion: (SuggestedDocument) -> Unit,
    onAddDocumentClick: () -> Unit,
    onOpenDocument: (VaultDocument) -> Unit,
    onTogglePin: (VaultDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pinnedDocs = documents.filter { it.pinned }
    val unpinnedDocs = documents.filter { !it.pinned }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Career Vault",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Welcome back, ${ownerName.substringBefore(' ').ifBlank { "Owner" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onScanFolderClick,
                        modifier = Modifier.testTag("scan_folder_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = "Scan watch folder for documents",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp),
                        )
                    }
                }
            }

            item {
                AnimatedVisibility(visible = isAnalyzing) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = "On-Device AI scanning document locally…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            item {
                VaultHeroCard(
                    summary = summary,
                    syncStatus = syncStatus,
                    onSyncClick = onSyncClick,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            if (pendingSuggestions.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Detected Documents (${pendingSuggestions.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        pendingSuggestions.take(3).forEach { sug ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = sug.suggestedTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${sug.detectedCategory.displayLabel} · ${sug.fileName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApproveSuggestion(sug) },
                                            modifier = Modifier.weight(1f),
                                        ) { Text("Approve & Add") }
                                        OutlinedButton(
                                            onClick = { onIgnoreSuggestion(sug) },
                                            modifier = Modifier.weight(1f),
                                        ) { Text("Ignore") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("clear_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.content_desc_clear_search),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("vault_search_input"),
                )
            }

            item {
                CategoryFilterRow(
                    selected = selectedCategory,
                    onSelect = onSelectCategory,
                )
            }

            if (allDocumentsCount == 0) {
                item {
                    EmptyVaultState(
                        title = stringResource(R.string.empty_vault_title),
                        subtitle = "Tap Add Document to import Aadhaar, PAN, Marksheet, Certificates, or Resumes (multi-select supported!).",
                        showIllustration = true,
                    )
                }
            } else if (documents.isEmpty()) {
                item {
                    EmptyVaultState(
                        title = stringResource(R.string.empty_filter_title),
                        subtitle = stringResource(R.string.empty_filter_subtitle),
                        showIllustration = false,
                    )
                }
            } else {
                if (pinnedDocs.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = stringResource(R.string.pinned_section),
                            count = pinnedDocs.size,
                        )
                    }
                    items(pinnedDocs, key = { "pin_${it.id}" }) { doc ->
                        DocumentCard(
                            document = doc,
                            onClick = { onOpenDocument(doc) },
                            onTogglePin = { onTogglePin(doc) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                if (unpinnedDocs.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(2.dp))
                        SectionHeader(
                            title = stringResource(R.string.all_documents_section),
                            count = unpinnedDocs.size,
                        )
                    }
                    items(unpinnedDocs, key = { "doc_${it.id}" }) { doc ->
                        DocumentCard(
                            document = doc,
                            onClick = { onOpenDocument(doc) },
                            onTogglePin = { onTogglePin(doc) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onAddDocumentClick,
            icon = { Icon(imageVector = Icons.Rounded.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.action_add_document)) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_document_fab"),
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(50),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
