package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CredentialStatus
import com.example.data.DocumentCategory
import com.example.data.VaultDocument
import com.example.ui.components.DocumentCard
import com.example.ui.components.EmptyVaultState
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.SyncTeal
import com.example.ui.theme.WarningAmber

@Composable
fun CredentialsScreen(
    documents: List<VaultDocument>,
    onOpenDocument: (VaultDocument) -> Unit,
    onTogglePin: (VaultDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val credentialDocs = documents.filter {
        it.category == DocumentCategory.CERTIFICATE ||
            it.category == DocumentCategory.OFFER_LETTER ||
            it.category == DocumentCategory.TRANSCRIPT ||
            !it.expiryDate.isNullOrBlank()
    }
    val active = credentialDocs.filter { it.credentialStatus == CredentialStatus.ACTIVE }
    val attention = credentialDocs.filter {
        it.credentialStatus == CredentialStatus.EXPIRING_SOON || it.credentialStatus == CredentialStatus.EXPIRED
    }
    val archived = credentialDocs.filter { it.credentialStatus == CredentialStatus.ARCHIVED }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Credentials Tracker",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Monitor active certificates, transcripts, offers, and renewal dates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatusMetricCard(
                        count = active.size,
                        label = "Active",
                        accent = SyncTeal,
                        modifier = Modifier.weight(1f),
                    )
                    StatusMetricCard(
                        count = attention.count { it.credentialStatus == CredentialStatus.EXPIRING_SOON },
                        label = "Expiring",
                        accent = WarningAmber,
                        modifier = Modifier.weight(1f),
                    )
                    StatusMetricCard(
                        count = attention.count { it.credentialStatus == CredentialStatus.EXPIRED },
                        label = "Expired",
                        accent = DangerCrimson,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (credentialDocs.isEmpty()) {
                item {
                    EmptyVaultState(
                        title = stringResource(R.string.empty_credentials_title),
                        subtitle = stringResource(R.string.empty_credentials_subtitle),
                        showIllustration = false,
                    )
                }
            } else {
                if (attention.isNotEmpty()) {
                    item {
                        Text(
                            text = "Needs Attention",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = WarningAmber,
                        )
                    }
                    items(attention, key = { "attn_${it.id}" }) { doc ->
                        DocumentCard(
                            document = doc,
                            onClick = { onOpenDocument(doc) },
                            onTogglePin = { onTogglePin(doc) },
                        )
                    }
                }

                if (active.isNotEmpty()) {
                    item {
                        Text(
                            text = "Active Credentials",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(active, key = { "act_${it.id}" }) { doc ->
                        DocumentCard(
                            document = doc,
                            onClick = { onOpenDocument(doc) },
                            onTogglePin = { onTogglePin(doc) },
                        )
                    }
                }

                if (archived.isNotEmpty()) {
                    item {
                        Text(
                            text = "Archived",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(archived, key = { "arch_${it.id}" }) { doc ->
                        DocumentCard(
                            document = doc,
                            onClick = { onOpenDocument(doc) },
                            onTogglePin = { onTogglePin(doc) },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StatusMetricCard(
    count: Int,
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
