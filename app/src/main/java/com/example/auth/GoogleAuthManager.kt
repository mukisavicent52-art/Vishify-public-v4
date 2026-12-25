package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.Patterns
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private const val TAG = "Auth"
private const val FIREBASE_MISSING_MSG =
    "Firebase failed to initialize for this build. Restart the app or tap Continue as Guest."

private fun isFirebaseInitialized(): Boolean =
    runCatching { FirebaseApp.getInstance() }.isSuccess

private val authSessionScope: CoroutineScope by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}

fun persistRememberPreferenceAsync(block: suspend () -> Unit) {
    authSessionScope.launch {
        withContext(NonCancellable) {
            runCatching { block() }
        }
    }
}

suspend fun clearCredentialStateSafely(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            CredentialManager.create(context.applicationContext)
                .clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { e ->
            Log.w(TAG, "Failed to clear credential state: ${e.message}")
        }
    }
}

internal fun sanitizeEmailInput(email: String): String =
    email.replace(Regex("[\\r\\n\\u200B-\\u200D\\uFEFF]"), "").trim()

internal fun sanitizePasswordInput(password: String): String =
    password.replace(Regex("[\\r\\n\\u200B-\\u200D\\uFEFF]"), "")

fun signInWithEmailPassword(
    email: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onPrepareSession: suspend () -> Unit = {},
    onPersistSession: suspend (String?) -> Unit = {}
) {
    val cleanEmail = sanitizeEmailInput(email)
    val cleanPassword = sanitizePasswordInput(password)
    if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (cleanPassword.isBlank()) {
        onAuthError("Please enter your password.")
        return
    }
    if (cleanPassword.length < 6) {
        onAuthError("Password must be at least 6 characters. Check your password or tap Forgot Password?.")
        return
    }
    if (!isFirebaseInitialized()) {
        onAuthError(FIREBASE_MISSING_MSG)
        return
    }

    authSessionScope.launch {
        try {
            withContext(NonCancellable) { onPrepareSession() }
            runCatching { Firebase.auth.useAppLanguage() }
            val result = Firebase.auth.signInWithEmailAndPassword(cleanEmail, cleanPassword).await()
            val resolvedEmail = result.user?.email ?: cleanEmail
            withContext(NonCancellable) { onPersistSession(resolvedEmail) }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-in rejected: ${e.message}")
            onAuthError(mapFirebaseAuthError(e))
        }
    }
}

fun signUpWithEmailPassword(
    displayName: String,
    email: String,
    password: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onPrepareSession: suspend () -> Unit = {},
    onPersistSession: suspend (String?) -> Unit = {},
    onFirstSignUpDetected: suspend (String) -> Unit = {}
) {
    val cleanName = displayName.trim().take(60)
    val cleanEmail = sanitizeEmailInput(email)
    val cleanPassword = sanitizePasswordInput(password)
    if (cleanName.length < 2) {
        onAuthError("Please enter a display name (at least 2 characters).")
        return
    }
    if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
        onAuthError("Please enter a valid email address.")
        return
    }
    if (cleanPassword.length < 6) {
        onAuthError("Password must be at least 6 characters.")
        return
    }
    if (!isFirebaseInitialized()) {
        onAuthError(FIREBASE_MISSING_MSG)
        return
    }

    authSessionScope.launch {
        try {
            withContext(NonCancellable) { onPrepareSession() }
            runCatching { Firebase.auth.useAppLanguage() }
            val result = Firebase.auth.createUserWithEmailAndPassword(cleanEmail, cleanPassword).await()
            val user = result.user
            if (user != null) {
                runCatching {
                    user.updateProfile(
                        userProfileChangeRequest {
                            this.displayName = cleanName
                        }
                    ).await()
                }
                runCatching { user.reload().await() }
                withContext(NonCancellable) { onFirstSignUpDetected(user.uid) }
            }
            val resolvedEmail = user?.email ?: cleanEmail
            withContext(NonCancellable) { onPersistSession(resolvedEmail) }
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-up failed: ${e.message}")
            onAuthError(mapFirebaseAuthError(e))
        }
    }
}

fun sendPasswordReset(
    email: String,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit,
    scope: CoroutineScope
) {
    val cleanEmail = sanitizeEmailInput(email)
    if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
        onError("Enter your email address first to reset your password.")
        return
    }
    if (!isFirebaseInitialized()) {
        onError(FIREBASE_MISSING_MSG)
        return
    }
    scope.launch {
        try {
            runCatching { Firebase.auth.useAppLanguage() }
            Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
            onSuccess("Password reset email sent to $cleanEmail.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed: ${e.message}")
            onError(mapFirebaseAuthError(e))
        }
    }
}

internal fun mapFirebaseAuthErrorMessage(
    errorCode: String?,
    localizedMessage: String?
): String {
    val msgLower = localizedMessage.orEmpty().lowercase()
    return when {
        errorCode == "ERROR_WEAK_PASSWORD" ->
            "Password is too weak. Use at least 6 characters."
        errorCode == "ERROR_EMAIL_ALREADY_IN_USE" ->
            "An account already exists with this email. Try signing in instead."
        errorCode == "ERROR_USER_NOT_FOUND" ->
            "No account found for this email address. Tap Create Account if you're new."
        errorCode == "ERROR_INVALID_EMAIL" ->
            "Please enter a valid email address."
        errorCode == "ERROR_WRONG_PASSWORD" ->
            "Incorrect password. Try again or tap Forgot password?"
        errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
            "This email uses a different sign-in method. Try Email & Password, then link Google in settings."
        errorCode == "ERROR_INVALID_CREDENTIAL" ||
            errorCode == "ERROR_INVALID_LOGIN_CREDENTIALS" ||
            errorCode == "INVALID_LOGIN_CREDENTIALS" ||
            msgLower.contains("supplied auth credential is incorrect") ||
            msgLower.contains("invalid_login_credentials") ->
            "Incorrect email or password, or no password account exists for this email yet. Try Forgot password?, Create Account, or Continue with Google."
        errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
            "This sign-in method is not enabled yet in Firebase Console (Authentication -> Sign-in method)."
        errorCode == "CONFIGURATION_NOT_FOUND" || msgLower.contains("configuration_not_found") ->
            "Firebase Authentication is not configured for this project yet. Enable Email/Password and Google in Firebase Console (Authentication -> Sign-in method)."
        errorCode == "ERROR_APP_NOT_AUTHORIZED" || msgLower.contains("not authorized to use firebase authentication") ->
            "This app build is not authorized in Firebase Auth. Verify package \"com.vishify.ug\" and SHA-1/SHA-256 fingerprints in Firebase Console."
        errorCode == "ERROR_INVALID_API_KEY" || msgLower.contains("api key not valid") ->
            "The Firebase API key in google-services.json is invalid or restricted. Check app/google-services.json and Google Cloud API key restrictions."
        errorCode == "ERROR_INTERNAL_ERROR" || msgLower.contains("an internal error has occurred") ->
            "Firebase Authentication encountered an internal error. Verify network access and that Email/Password & Google providers are enabled in Firebase Console."
        errorCode == "ERROR_USER_DISABLED" ->
            "This account has been disabled in Firebase Authentication."
        errorCode == "ERROR_TOO_MANY_REQUESTS" ->
            "Too many unsuccessful attempts. Please wait a moment and try again."
        else -> localizedMessage?.takeIf { it.isNotBlank() } ?: "Authentication failed."
    }
}

private fun mapFirebaseAuthError(error: Exception): String = when (error) {
    is FirebaseAuthWeakPasswordException ->
        mapFirebaseAuthErrorMessage("ERROR_WEAK_PASSWORD", error.localizedMessage)
    is FirebaseAuthUserCollisionException ->
        mapFirebaseAuthErrorMessage("ERROR_EMAIL_ALREADY_IN_USE", error.localizedMessage)
    is FirebaseAuthInvalidUserException ->
        mapFirebaseAuthErrorMessage("ERROR_USER_NOT_FOUND", error.localizedMessage)
    is FirebaseAuthInvalidCredentialsException ->
        mapFirebaseAuthErrorMessage(error.errorCode, error.localizedMessage)
    is FirebaseNetworkException ->
        "Network error during authentication. Check your internet connection and try again."
    is FirebaseAuthException ->
        mapFirebaseAuthErrorMessage(error.errorCode, error.localizedMessage)
    else ->
        mapFirebaseAuthErrorMessage(null, error.localizedMessage)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun classifyGoogleCredentialError(
    isCancellationException: Boolean,
    isProviderConfigException: Boolean,
    isNoCredentialException: Boolean,
    rawMessage: String?,
    appPackage: String = "com.vishify.ug",
    sha1Fingerprint: String? = null
): Pair<Boolean, String> {
    val cleanRaw = rawMessage.orEmpty().trim()
    val lower = cleanRaw.lowercase()
    val shaNote = sha1Fingerprint?.takeIf { it.isNotBlank() }
        ?.let { " Current APK SHA-1: $it." }
        .orEmpty()

    if (lower.contains("network") || lower.contains("timeout") || lower.contains("connection") ||
        lower.contains("7:") || lower.contains("unreachable")
    ) {
        return false to "Network error while contacting Google Sign-In. Check your connection and try again."
    }

    if (isCancellationException) {
        val looksLikeConfigOrSystemAbort = lower.contains("developer") ||
            lower.contains("blocked") ||
            lower.contains("reauth") ||
            lower.contains("28444") ||
            lower.contains("sha") ||
            lower.contains("client") ||
            lower.contains("config") ||
            lower.contains("unregistered") ||
            lower.contains("signature") ||
            lower.contains("whitelist") ||
            lower.contains("internal error") ||
            lower.contains("api_not_connected") ||
            lower.contains("error returned from framework") ||
            lower.contains("16:") ||
            lower.contains("10:") ||
            lower.contains("token")
        if (!looksLikeConfigOrSystemAbort && (
                lower.isBlank() ||
                    lower.contains("cancelled by the user") ||
                    lower.contains("canceled by the user") ||
                    lower.contains("activity is cancelled") ||
                    lower.contains("user canceled") ||
                    lower.contains("user cancelled")
                )
        ) {
            return true to "Google Sign-In was cancelled."
        }
        return false to "Google Sign-In failed after account selection ($cleanRaw). Verify Firebase Console has Android app \"$appPackage\" with this build's SHA-1 and Google sign-in enabled.$shaNote"
    }

    return when {
        isProviderConfigException ->
            false to "Google Sign-In provider is unavailable on this device. Update Google Play Services or use Email & Password."
        isNoCredentialException ->
            false to "No Google credential was returned. Make sure a Google account is signed in on this device, register SHA-1 in Firebase Console for \"$appPackage\", and enable the Google provider.$shaNote"
        lower.contains("28444") || lower.contains("developer") || lower.contains("10:") ||
            lower.contains("unregistered") || lower.contains("signature") || lower.contains("whitelist") ->
            false to "Google OAuth mismatch (DEVELOPER_ERROR): register this build's SHA-1 under \"$appPackage\" in Firebase Console.$shaNote"
        lower.contains("blocked") ->
            false to "Google Sign-In prompt is temporarily cooldown-blocked after repeated cancellations. Wait a moment or use Email & Password."
        else ->
            false to cleanRaw.ifBlank { "Google Sign-In failed. Use Email & Password or retry." }
    }
}

private fun resolveAppSigningSha1(context: Context): String? {
    return runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = pkgInfo.signingInfo
            val signers = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
        }
        certBytes?.let { bytes ->
            val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
            digest.joinToString(":") { "%02X".format(it) }
        }
    }.getOrNull()
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
    onPrepareSession: suspend () -> Unit = {},
    onPersistSession: suspend (String?) -> Unit = {},
    onFirstSignUpDetected: suspend (String) -> Unit = {}
) {
    if (!isFirebaseInitialized()) {
        onAuthError(FIREBASE_MISSING_MSG)
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId == null) {
        onAuthError("Google Sign-In requires default_web_client_id from google-services.json. Add the Web OAuth client in Firebase Console or sign in with Email & Password.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Google Sign-In requires an active screen context.")
        return
    }
    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(
            GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        )
        .build()
    val fallbackRequest = GetCredentialRequest.Builder()
        .addCredentialOption(
            GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
        )
        .build()

    authSessionScope.launch {
        try {
            withContext(NonCancellable) { onPrepareSession() }
            val cred = try {
                credentialManager.getCredential(activity, primaryRequest).credential
            } catch (primaryError: NoCredentialException) {
                Log.w(TAG, "Primary Google button flow returned NoCredentialException; trying GetGoogleIdOption fallback: ${primaryError.message}")
                credentialManager.getCredential(activity, fallbackRequest).credential
            }

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                if (googleCred.idToken.isBlank()) {
                    onAuthError("Google returned an empty sign-in token. Please try again or use Email & Password.")
                    return@launch
                }
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                runCatching { Firebase.auth.useAppLanguage() }
                val result = Firebase.auth.signInWithCredential(firebaseCred).await()
                val newUid = result.user?.uid
                if (result.additionalUserInfo?.isNewUser == true && !newUid.isNullOrBlank()) {
                    withContext(NonCancellable) { onFirstSignUpDetected(newUid) }
                }
                val resolvedEmail = result.user?.email ?: googleCred.id
                withContext(NonCancellable) { onPersistSession(resolvedEmail) }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "Invalid Google ID token returned by Credential Manager", e)
            onAuthError("Google returned an invalid sign-in token. Please try again or use Email & Password.")
        } catch (e: GetCredentialCancellationException) {
            val raw = listOfNotNull(e.errorMessage?.toString(), e.message).joinToString(" ").trim()
            val sha1 = resolveAppSigningSha1(context)
            Log.w(TAG, "Google Sign-In cancellation: type=${e.type} msg=$raw sha1=$sha1", e)
            val (genuineCancel, mappedMsg) = classifyGoogleCredentialError(
                isCancellationException = true,
                isProviderConfigException = false,
                isNoCredentialException = false,
                rawMessage = raw,
                appPackage = context.packageName,
                sha1Fingerprint = sha1
            )
            if (genuineCancel) {
                onAuthCancelled()
            } else {
                onAuthError(mappedMsg)
            }
        } catch (e: GetCredentialException) {
            val raw = listOfNotNull(e.errorMessage?.toString(), e.message).joinToString(" ").trim()
            val sha1 = resolveAppSigningSha1(context)
            Log.e(TAG, "Google Sign-In CredentialException: type=${e.type} msg=$raw sha1=$sha1", e)
            val (_, mappedMsg) = classifyGoogleCredentialError(
                isCancellationException = false,
                isProviderConfigException = e is GetCredentialProviderConfigurationException,
                isNoCredentialException = e is NoCredentialException,
                rawMessage = raw,
                appPackage = context.packageName,
                sha1Fingerprint = sha1
            )
            onAuthError(mappedMsg)
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed during Firebase token exchange", e)
            onAuthError(mapFirebaseAuthError(e))
        }
    }
}

private fun resolveWebClientId(context: Context): String? = runCatching {
    context.getString(R.string.default_web_client_id)
}.getOrNull()?.trim()?.takeIf { it.isNotBlank() }

fun signOutUser(
    credentialManager: CredentialManager,
    onSignOutComplete: () -> Unit = {}
) {
    authSessionScope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
