package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.ui.AuthScreen
import com.example.ui.VaultViewModel
import com.example.ui.screens.AddEditDocumentSheet
import com.example.ui.screens.CredentialsScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.ProfileSyncScreen
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.CareerVaultTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class VaultTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    VAULT("vault", R.string.nav_vault, Icons.Rounded.Folder, Icons.Outlined.Folder),
    CREDENTIALS("credentials", R.string.nav_credentials, Icons.Rounded.WorkspacePremium, Icons.Outlined.WorkspacePremium),
    PROFILE("profile", R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.Person),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CareerVaultTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedVaultHost(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email?.substringBefore('@') ?: "Vault Owner",
                userEmail = user.email,
            )
        }
    }
}

@Composable
private fun AuthenticatedVaultHost(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VaultViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as CareerVaultApp
                VaultViewModel(
                    repository = app.container.vaultRepository,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                )
            }
        }
    )

    val allDocs by viewModel.allDocuments.collectAsStateWithLifecycle()
    val filteredDocs by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val syncStatus by viewModel.globalSyncStatus.collectAsStateWithLifecycle()
    val lastSyncedMillis by viewModel.lastSyncedMillis.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val activeDraft by viewModel.activeDraft.collectAsStateWithLifecycle()
    val editingDoc by viewModel.editingDocument.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(VaultTab.VAULT) }
    var selectedDocId by remember { mutableStateOf<String?>(null) }
    val selectedDoc = allDocs.firstOrNull { it.id == selectedDocId }

    // Zero-permission Android Storage Access Framework document picker
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onDocumentPickedFromSaf(uri)
        }
    }

    val launchSafPicker = {
        openDocumentLauncher.launch(
            arrayOf(
                "application/pdf",
                "image/*",
                "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "text/plain",
                "*/*",
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && selectedDoc == null) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        VaultTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && selectedDoc == null) {
                    NavigationRail(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        VaultTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (selectedDoc != null) {
                        DocumentDetailScreen(
                            document = selectedDoc,
                            onBack = { selectedDocId = null },
                            onOpenFile = { viewModel.openDocument(selectedDoc) },
                            onShareFile = { viewModel.shareDocument(selectedDoc) },
                            onEdit = { viewModel.startEditDocument(selectedDoc) },
                            onTogglePin = { viewModel.togglePin(selectedDoc) },
                            onUpdateStatus = { status -> viewModel.updateStatus(selectedDoc, status) },
                            onDelete = {
                                viewModel.deleteDocument(selectedDoc) {
                                    selectedDocId = null
                                }
                            },
                        )
                    } else {
                        when (currentTab) {
                            VaultTab.VAULT -> VaultHomeScreen(
                                ownerName = userProfile?.displayName ?: userDisplayName,
                                documents = filteredDocs,
                                allDocumentsCount = allDocs.size,
                                summary = summary,
                                syncStatus = syncStatus,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onSyncClick = { viewModel.syncNow(silent = false) },
                                onAddDocumentClick = launchSafPicker,
                                onOpenDocument = { doc -> selectedDocId = doc.id },
                                onTogglePin = viewModel::togglePin,
                            )

                            VaultTab.CREDENTIALS -> CredentialsScreen(
                                documents = allDocs,
                                onOpenDocument = { doc -> selectedDocId = doc.id },
                                onTogglePin = viewModel::togglePin,
                            )

                            VaultTab.PROFILE -> ProfileSyncScreen(
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                profile = userProfile,
                                summary = summary,
                                syncStatus = syncStatus,
                                lastSyncedMillis = lastSyncedMillis,
                                isSaving = isSaving,
                                onSaveProfile = viewModel::saveProfile,
                                onSyncNow = { viewModel.syncNow(silent = false) },
                                onSignOut = {
                                    selectedDocId = null
                                    signOut(credentialManager, scope)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    activeDraft?.let { draft ->
        AddEditDocumentSheet(
            initialDraft = draft,
            isEditing = editingDoc != null,
            isSaving = isSaving,
            onDismiss = viewModel::dismissDraftSheet,
            onSave = viewModel::saveDraft,
        )
    }
}
