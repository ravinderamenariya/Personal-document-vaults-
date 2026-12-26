package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Grading
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CredentialStatus
import com.example.data.DocumentCategory
import com.example.data.SyncState
import com.example.data.VaultDocument
import com.example.data.formatFileSize
import com.example.ui.GlobalSyncStatus
import com.example.ui.VaultUiSummary
import com.example.ui.theme.CatCertificate
import com.example.ui.theme.CatCoverLetter
import com.example.ui.theme.CatOfferLetter
import com.example.ui.theme.CatOther
import com.example.ui.theme.CatPortfolio
import com.example.ui.theme.CatResume
import com.example.ui.theme.CatTranscript
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.DangerCrimsonContainer
import com.example.ui.theme.SyncTeal
import com.example.ui.theme.SyncTealContainer
import com.example.ui.theme.SyncTealLight
import com.example.ui.theme.VaultNavy
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun categoryIcon(category: DocumentCategory): ImageVector = when (category) {
    DocumentCategory.AADHAAR -> Icons.Outlined.Fingerprint
    DocumentCategory.PAN_CARD -> Icons.Outlined.CreditCard
    DocumentCategory.MARKSHEET -> Icons.Outlined.Grading
    DocumentCategory.PASSPORT -> Icons.Rounded.Flight
    DocumentCategory.ID_PROOF -> Icons.Outlined.Badge
    DocumentCategory.RESUME -> Icons.Outlined.Description
    DocumentCategory.CERTIFICATE -> Icons.Outlined.WorkspacePremium
    DocumentCategory.COVER_LETTER -> Icons.Rounded.MailOutline
    DocumentCategory.OFFER_LETTER -> Icons.Outlined.WorkOutline
    DocumentCategory.TRANSCRIPT -> Icons.Outlined.School
    DocumentCategory.PORTFOLIO -> Icons.Rounded.AutoAwesome
    DocumentCategory.OTHER -> Icons.Outlined.Folder
}

fun categoryColor(category: DocumentCategory): Color = when (category) {
    DocumentCategory.AADHAAR -> Color(0xFF0284C7)
    DocumentCategory.PAN_CARD -> Color(0xFF2563EB)
    DocumentCategory.MARKSHEET -> Color(0xFFD97706)
    DocumentCategory.PASSPORT -> Color(0xFF0F766E)
    DocumentCategory.ID_PROOF -> Color(0xFF6366F1)
    DocumentCategory.RESUME -> CatResume
    DocumentCategory.CERTIFICATE -> CatCertificate
    DocumentCategory.COVER_LETTER -> CatCoverLetter
    DocumentCategory.OFFER_LETTER -> CatOfferLetter
    DocumentCategory.TRANSCRIPT -> CatTranscript
    DocumentCategory.PORTFOLIO -> CatPortfolio
    DocumentCategory.OTHER -> CatOther
}

@Composable
fun VaultHeroCard(
    summary: VaultUiSummary,
    syncStatus: GlobalSyncStatus,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_vault_banner_1798286533968)
    } else {
        null
    }
    val (parallaxX, parallaxY) = rememberParallaxTilt(maxDegrees = 5f)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = VaultNavy),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(152.dp)
            .graphicsLayer {
                rotationX = parallaxX
                rotationY = parallaxY
                cameraDistance = 14f * density
            }
            .interactive3DTilt(maxTiltDegrees = 6f),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = R.drawable.img_vault_banner_1798286533968,
                contentDescription = stringResource(R.string.content_desc_vault_banner),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                VaultNavy.copy(alpha = 0.88f),
                                VaultNavy.copy(alpha = 0.45f),
                                Color.Transparent,
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val statusLabel = when (syncStatus) {
                        GlobalSyncStatus.SYNCING -> stringResource(R.string.sync_status_syncing)
                        GlobalSyncStatus.ERROR -> stringResource(R.string.sync_status_error)
                        GlobalSyncStatus.PENDING -> stringResource(R.string.sync_status_pending)
                        GlobalSyncStatus.SYNCED, GlobalSyncStatus.IDLE ->
                            if (summary.pendingCount + summary.errorCount > 0) "${summary.pendingCount + summary.errorCount} pending"
                            else stringResource(R.string.sync_status_synced)
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = if (syncStatus == GlobalSyncStatus.ERROR) Icons.Rounded.CloudOff else Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = if (syncStatus == GlobalSyncStatus.ERROR) Color(0xFFFCA5A5) else SyncTealLight,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }

                    IconButton(
                        onClick = onSyncClick,
                        modifier = Modifier.testTag("sync_now_icon_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = stringResource(R.string.content_desc_sync),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    HeroStat(value = summary.totalCount.toString(), label = "Documents")
                    HeroStat(value = summary.pinnedCount.toString(), label = "Pinned")
                    HeroStat(value = formatFileSize(summary.totalBytes), label = "Cached")
                    if (summary.expiringCount > 0) {
                        HeroStat(
                            value = summary.expiringCount.toString(),
                            label = "Expiring",
                            accent = Color(0xFFFCD34D),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStat(
    value: String,
    label: String,
    accent: Color = Color.White,
) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
        )
    }
}

@Composable
fun CategoryFilterRow(
    selected: DocumentCategory?,
    onSelect: (DocumentCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("All") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.testTag("filter_chip_all"),
            )
        }
        items(DocumentCategory.entries) { cat ->
            FilterChip(
                selected = selected == cat,
                onClick = { onSelect(if (selected == cat) null else cat) },
                label = { Text(cat.displayLabel) },
                leadingIcon = {
                    Icon(
                        imageVector = categoryIcon(cat),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.testTag("filter_chip_${cat.name.lowercase()}"),
            )
        }
    }
}

@Composable
fun DocumentCard(
    document: VaultDocument,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = categoryColor(document.category)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .interactive3DTilt(maxTiltDegrees = 4f)
            .clickable(onClick = onClick)
            .testTag("document_card_${document.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = categoryIcon(document.category),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val subtitle = buildString {
                    append(document.category.displayLabel)
                    if (!document.maskedNumber.isNullOrBlank()) {
                        append(" · ")
                        append(document.maskedNumber)
                    } else if (!document.issuer.isNullOrBlank()) {
                        append(" · ")
                        append(document.issuer)
                    }
                    append(" · ")
                    append(formatFileSize(document.fileSizeBytes))
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SyncStateBadge(document.syncState)
                    if (document.credentialStatus != CredentialStatus.ACTIVE) {
                        CredentialStatusBadge(document.credentialStatus)
                    } else if (!document.expiryDate.isNullOrBlank()) {
                        Text(
                            text = "Exp ${document.expiryDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("pin_button_${document.id}"),
            ) {
                Icon(
                    imageVector = if (document.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.content_desc_pin_toggle),
                    tint = if (document.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun SyncStateBadge(syncState: SyncState) {
    val (label, bg, fg, icon) = when (syncState) {
        SyncState.SYNCED -> Quad("Synced", SyncTealContainer, SyncTeal, Icons.Rounded.CloudDone)
        SyncState.PENDING_UPLOAD, SyncState.PENDING_DELETE -> Quad(
            "Pending",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Rounded.CloudQueue,
        )
        SyncState.ERROR -> Quad("Retry", DangerCrimsonContainer, DangerCrimson, Icons.Rounded.ErrorOutline)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}

@Composable
fun CredentialStatusBadge(status: CredentialStatus) {
    val (bg, fg) = when (status) {
        CredentialStatus.ACTIVE -> SyncTealContainer to SyncTeal
        CredentialStatus.EXPIRING_SOON -> WarningAmberContainer to WarningAmber
        CredentialStatus.EXPIRED -> DangerCrimsonContainer to DangerCrimson
        CredentialStatus.ARCHIVED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = status.displayLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun EmptyVaultState(
    title: String,
    subtitle: String,
    showIllustration: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showIllustration) {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_empty_vault_1798286533667)
            } else {
                null
            }
            AsyncImage(
                model = R.drawable.img_empty_vault_1798286533667,
                contentDescription = stringResource(R.string.content_desc_empty_vault),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(164.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Spacer(Modifier.height(16.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

fun formatTimestampShort(millis: Long): String {
    if (millis <= 0L) return "Just now"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
