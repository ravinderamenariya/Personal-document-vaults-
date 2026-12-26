package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.PersonalGalleryScreen
import com.example.ui.screens.PinLockScreen
import com.example.ui.screens.ProfileSyncScreen
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.CareerVaultTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class VaultTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    VAULT("vault", "Vault", Icons.Rounded.Folder, Icons.Outlined.Folder),
    GALLERY("gallery", "Gallery", Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary),
    AI_CHAT("ai_chat", "AI Chat", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    PROFILE("profile", "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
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
    val context = LocalContext.current
    val app = context.applicationContext as CareerVaultApp
    val pinSecurity = app.container.pinSecurity

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isAppUnlocked by remember { mutableStateOf(!pinSecurity.isPinEnabled()) }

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
    } else if (!isAppUnlocked && pinSecurity.isPinEnabled()) {
        PinLockScreen(
            onVerifyPin = pinSecurity::verifyPin,
            onUnlocked = { isAppUnlocked = true },
        )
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
                    assistant = app.container.localAssistant,
                    pinSecurity = app.container.pinSecurity,
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                )
            }
        }
    )

    val allDocs by viewModel.allDocuments.collectAsStateWithLifecycle()
    val filteredDocs by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val galleryItems by viewModel.galleryItems.collectAsStateWithLifecycle()
    val pendingSuggestions by viewModel.pendingSuggestions.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val syncStatus by viewModel.globalSyncStatus.collectAsStateWithLifecycle()
    val lastSyncedMillis by viewModel.lastSyncedMillis.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val activeDraft by viewModel.activeDraft.collectAsStateWithLifecycle()
    val editingDoc by viewModel.editingDocument.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isScanningFolder by viewModel.isScanningFolder.collectAsStateWithLifecycle()
    val watchFolderUri by viewModel.watchFolderUri.collectAsStateWithLifecycle()
    val autoScanEnabled by viewModel.autoScanEnabled.collectAsStateWithLifecycle()
    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    var currentTab by remember { mutableStateOf(VaultTab.VAULT) }
    var selectedDocId by remember { mutableStateOf<String?>(null) }
    var showPinSetup by remember { mutableStateOf(false) }
    val selectedDoc = allDocs.firstOrNull { it.id == selectedDocId }

    // Runtime notification permission launcher (Android 13+)
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* handled gracefully; in-app suggestion banner always works even if denied */ }

    // Zero-permission multi-document SAF picker (supports Google Drive & local folders natively)
    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onMultipleDocumentsPicked(uris)
        }
    }

    // Zero-permission Android Photo Picker for Private Personal Gallery
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addGalleryPhotos(uris)
        }
    }

    // Zero-permission Watch Folder tree picker (Play-Policy compliant!)
    val watchFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.setWatchFolderAndScan(context, treeUri)
        }
    }

    val launchSafPicker = {
        openDocumentsLauncher.launch(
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

    if (showPinSetup) {
        PinLockScreen(
            isSetupMode = true,
            onVerifyPin = { false },
            onPinConfirmed = { pin -> viewModel.enablePin(pin) },
            onCancel = { showPinSetup = false },
            onUnlocked = { showPinSetup = false },
        )
        return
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
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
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
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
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
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 16 }) togetherWith
                                    (fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 16 })
                            },
                            label = "tabTransition",
                        ) { tab ->
                            when (tab) {
                                VaultTab.VAULT -> VaultHomeScreen(
                                    ownerName = userProfile?.displayName ?: userDisplayName,
                                    documents = filteredDocs,
                                    allDocumentsCount = allDocs.size,
                                    pendingSuggestions = pendingSuggestions,
                                    summary = summary,
                                    syncStatus = syncStatus,
                                    isAnalyzing = isSaving,
                                    searchQuery = searchQuery,
                                    selectedCategory = selectedCategory,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onSelectCategory = viewModel::selectCategory,
                                    onSyncClick = { viewModel.syncNow(silent = false) },
                                    onScanFolderClick = { viewModel.scanWatchFolderNow(context) },
                                    onApproveSuggestion = viewModel::approveSuggestion,
                                    onIgnoreSuggestion = viewModel::ignoreSuggestion,
                                    onAddDocumentClick = launchSafPicker,
                                    onOpenDocument = { doc -> selectedDocId = doc.id },
                                    onTogglePin = viewModel::togglePin,
                                )

                                VaultTab.GALLERY -> PersonalGalleryScreen(
                                    items = galleryItems,
                                    isPinEnabled = isPinEnabled,
                                    onAddPhotosClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onPromoteToVault = viewModel::promoteGalleryItemToVault,
                                    onShareItem = viewModel::shareGalleryItem,
                                    onDeleteItem = viewModel::deleteGalleryItem,
                                )

                                VaultTab.AI_CHAT -> AiChatScreen(
                                    messages = chatMessages,
                                    allDocuments = allDocs,
                                    onSendMessage = viewModel::sendChatMessage,
                                    onOpenDocument = { doc -> selectedDocId = doc.id },
                                )

                                VaultTab.PROFILE -> ProfileSyncScreen(
                                    userDisplayName = userDisplayName,
                                    userEmail = userEmail,
                                    profile = userProfile,
                                    summary = summary,
                                    syncStatus = syncStatus,
                                    lastSyncedMillis = lastSyncedMillis,
                                    isSaving = isSaving,
                                    isPinEnabled = isPinEnabled,
                                    watchFolderUri = watchFolderUri,
                                    autoScanEnabled = autoScanEnabled,
                                    isScanningFolder = isScanningFolder,
                                    onSetupPinClick = { showPinSetup = true },
                                    onDisablePinClick = viewModel::disablePin,
                                    onPickWatchFolderClick = { watchFolderLauncher.launch(null) },
                                    onToggleAutoScan = { enabled -> viewModel.toggleAutoScan(context, enabled) },
                                    onScanFolderNowClick = { viewModel.scanWatchFolderNow(context) },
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
