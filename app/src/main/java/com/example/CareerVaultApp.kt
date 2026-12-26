package com.example

import android.app.Application
import com.example.ai.LocalVaultAssistant
import com.example.ai.OnDeviceDocumentAi
import com.example.data.CareerVaultDatabase
import com.example.data.DocumentFileStore
import com.example.data.VaultNotificationHelper
import com.example.data.VaultRepository
import com.example.security.PinSecurityManager
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(application: Application) {
    val database: CareerVaultDatabase by lazy {
        CareerVaultDatabase.getInstance(application)
    }
    val fileStore: DocumentFileStore by lazy {
        DocumentFileStore(application)
    }
    val documentAi: OnDeviceDocumentAi by lazy {
        OnDeviceDocumentAi(application)
    }
    val localAssistant: LocalVaultAssistant by lazy {
        LocalVaultAssistant()
    }
    val pinSecurity: PinSecurityManager by lazy {
        PinSecurityManager(application)
    }
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
    }
    val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            db = firestore,
            dao = database.vaultDocumentDao(),
            galleryDao = database.personalGalleryDao(),
            suggestionDao = database.suggestedDocumentDao(),
            fileStore = fileStore,
            documentAi = documentAi,
        )
    }
}

class CareerVaultApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        VaultNotificationHelper.createChannel(this)
    }
}
