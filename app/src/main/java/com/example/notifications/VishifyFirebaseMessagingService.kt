package com.example.notifications

import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class VishifyFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        VishifyPushManager.ensureChannel(applicationContext)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        VishifyPushManager.cacheToken(applicationContext, token)
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return
        val enabled = VishifyPushManager.isPushEnabled(applicationContext)
        serviceScope.launch {
            runCatching {
                val dbId = getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                VishifyPushManager.syncTokenToFirestore(applicationContext, db, uid, token, enabled)
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync refreshed FCM token", err)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val title = (remoteMessage.notification?.title ?: data["title"] ?: "Vishify UG")
            .trim()
            .take(120)
            .ifEmpty { "Vishify UG" }
        val message = (remoteMessage.notification?.body ?: data["body"] ?: data["message"] ?: "New update available on Vishify UG")
            .trim()
            .take(500)
            .ifEmpty { "New update available on Vishify UG" }
        val category = VishifyPushManager.normalizeCategory(data["category"])
        val rawId = remoteMessage.messageId ?: data["notificationId"] ?: "fcm_${System.currentTimeMillis()}"
        val alertKey = "fcm_${VishifyPushManager.sanitizeFirestoreId(rawId)}"

        if (!VishifyPushManager.wasAlreadyDispatched(applicationContext, alertKey)) {
            VishifyPushManager.markDispatched(applicationContext, alertKey)
            VishifyPushManager.showSystemNotification(
                context = applicationContext,
                title = title,
                message = message,
                alertKey = alertKey,
                category = category
            )
        }

        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return
        serviceScope.launch {
            runCatching {
                val dbId = getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val docId = VishifyPushManager.sanitizeFirestoreId(rawId, prefix = "fcm")
                db.collection("users")
                    .document(uid)
                    .collection("notifications")
                    .document(docId)
                    .set(
                        mapOf(
                            "userId" to uid,
                            "title" to title,
                            "message" to message,
                            "category" to category,
                            "readFlag" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "Failed to mirror FCM payload to Firestore inbox", err)
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "VishifyFCMService"
    }
}
