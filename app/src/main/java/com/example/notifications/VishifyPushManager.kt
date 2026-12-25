package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import kotlin.math.abs

object VishifyPushManager {
    private const val TAG = "VishifyPushManager"
    const val CHANNEL_ID = "vishify_alerts_channel"
    const val CHANNEL_NAME = "Vishify UG Alerts"
    const val RELEASE_TOPIC = "vishify_releases"
    val SMALL_NOTIFICATION_ICON_RES: Int = R.drawable.ic_notification

    private const val PREFS_NAME = "vishify_push_prefs"
    private const val KEY_PUSH_ENABLED = "push_enabled"
    private const val KEY_FCM_TOKEN = "fcm_token"
    private const val KEY_DISPATCHED_IDS = "dispatched_alert_ids"

    private val allowedCategories = setOf("upload_approved", "upload_under_review", "upload_rejected", "playlist", "announcement", "moderation", "release", "system")

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val accentColor = ContextCompat.getColor(context, R.color.vishify_notification_accent)
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "New releases, upload moderation updates, playlists, and announcements"
                    enableLights(true)
                    lightColor = accentColor
                    enableVibration(true)
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), audioAttributes)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isPushEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PUSH_ENABLED, true)

    fun setPushEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PUSH_ENABLED, enabled)
            .apply()
    }

    fun getCachedToken(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FCM_TOKEN, null)

    fun cacheToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, token)
            .apply()
    }

    fun normalizeCategory(raw: String?): String {
        val candidate = raw?.trim()?.lowercase() ?: return "system"
        return if (candidate in allowedCategories) candidate else "system"
    }

    fun tokenDocumentId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun sanitizeFirestoreId(raw: String?, prefix: String = "push"): String {
        val cleaned = raw.orEmpty().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
        return if (cleaned.isNotBlank()) cleaned else "${prefix}_${System.currentTimeMillis()}"
    }

    fun wasAlreadyDispatched(context: Context, alertKey: String): Boolean {
        val existing = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_DISPATCHED_IDS, emptySet())
            .orEmpty()
        return alertKey in existing
    }

    fun markDispatched(context: Context, alertKey: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_DISPATCHED_IDS, emptySet()).orEmpty().toMutableList()
        if (alertKey !in updated) {
            updated.add(alertKey)
            val trimmed = if (updated.size > 150) updated.takeLast(150) else updated
            prefs.edit().putStringSet(KEY_DISPATCHED_IDS, trimmed.toSet()).apply()
        }
    }

    @SuppressLint("MissingPermission")
    fun showSystemNotification(
        context: Context,
        title: String,
        message: String,
        alertKey: String = System.currentTimeMillis().toString(),
        category: String = "system",
        bypassEnabledSetting: Boolean = false
    ): Boolean {
        ensureChannel(context)
        if (!bypassEnabledSetting && !isPushEnabled(context)) return false
        if (!hasNotificationPermission(context)) return false

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("vishify_push_category", normalizeCategory(category))
        }
        val requestCode = abs(alertKey.hashCode())
        val contentIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = ContextCompat.getColor(context, R.color.vishify_notification_accent)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(SMALL_NOTIFICATION_ICON_RES)
            .setColor(accentColor)
            .setContentTitle(title.trim().take(120).ifEmpty { "Vishify UG" })
            .setContentText(message.trim().take(500).ifEmpty { "New activity on Vishify UG" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.trim().take(500)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
            true
        }.getOrElse { error ->
            Log.w(TAG, "Unable to post system notification", error)
            false
        }
    }

    suspend fun syncTokenToFirestore(
        context: Context,
        db: FirebaseFirestore,
        uid: String,
        token: String,
        enabled: Boolean
    ): Result<Unit> = runCatching {
        cacheToken(context, token)
        val docId = tokenDocumentId(token)
        val payload = mapOf(
            "userId" to uid,
            "token" to token.take(1024),
            "platform" to "android",
            "enabled" to enabled,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users")
            .document(uid)
            .collection("fcmTokens")
            .document(docId)
            .set(payload)
            .await()
        Unit
    }

    suspend fun registerPushForUser(
        context: Context,
        db: FirebaseFirestore,
        uid: String,
        enabled: Boolean
    ): Result<String> = runCatching {
        ensureChannel(context)
        setPushEnabled(context, enabled)

        val messaging = FirebaseMessaging.getInstance()
        runCatching {
            if (enabled) {
                messaging.subscribeToTopic(RELEASE_TOPIC).await()
            } else {
                messaging.unsubscribeFromTopic(RELEASE_TOPIC).await()
            }
        }.onFailure { err ->
            Log.w(TAG, "FCM topic sync skipped or failed", err)
        }

        val token = messaging.token.await()
        require(token.isNotBlank()) { "FCM token returned blank" }
        cacheToken(context, token)
        syncTokenToFirestore(context, db, uid, token, enabled).getOrThrow()
        token
    }
}
