package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

object FirestoreProvider {
    private const val TAG = "FirestoreProvider"
    private val configuredDbIds = mutableSetOf<String>()

    fun getDatabase(context: Context): FirebaseFirestore {
        val appContext = context.applicationContext
        val databaseId = appContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)

        synchronized(this) {
            if (configuredDbIds.add(databaseId)) {
                try {
                    val cacheSettings = PersistentCacheSettings.newBuilder()
                        .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                        .build()
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(cacheSettings)
                        .build()
                    db.firestoreSettings = settings
                } catch (e: IllegalStateException) {
                    // Already started elsewhere in process; persistent cache remains active by default.
                    Log.w(TAG, "Firestore settings already initialized for $databaseId", e)
                }
            }
        }
        return db
    }
}
