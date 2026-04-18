package com.ncu.acadamichub

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class AcadamicHubApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            // Ensures Default FirebaseApp exists before any FirebaseAuth/Firestore usage.
            FirebaseApp.initializeApp(this)
        } catch (e: IllegalStateException) {
            // Already initialized is OK; keep the app running.
            Log.w("AcadamicHubApp", "FirebaseApp already initialized: ${e.message}")
        }
    }
}

