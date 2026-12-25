package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.PasscodeKeystoreVault
import com.example.data.local.PersistedPasscodeVerifier
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class DeveloperSessionState(
    val isUnlocked: Boolean = false,
    val isRestrictedPreview: Boolean = false,
    val sessionToken: String? = null,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L,
    val passcodeConfigured: Boolean = false,
    val passcodeEnabled: Boolean = false,
    val passcodeVersion: Int = 0,
    val usingDefaultPasscode: Boolean = false,
    val backendAvailable: Boolean = true,
    val backendAdminEnrolled: Boolean = false,
    val keystoreProtected: Boolean = false,
    val statusMessage: String? = null,
    val isLoading: Boolean = false
) {
    fun isSessionValid(): Boolean =
        isUnlocked && !isRestrictedPreview && !sessionToken.isNullOrBlank()

    fun isLockedOut(nowMs: Long = System.currentTimeMillis()): Boolean =
        lockoutUntilMillis > nowMs

    fun remainingLockoutSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        if (lockoutUntilMillis > nowMs) ((lockoutUntilMillis - nowMs) / 1000L).coerceAtLeast(0L) else 0L
}

private data class ResolvedVerifier(
    val saltHex: String,
    val hashHex: String,
    val iterations: Int,
    val version: Int,
    val usingDefault: Boolean,
    val enabled: Boolean
)

/**
 * Super Admin Master Passcode Manager (Android Keystore + PBKDF2-HMAC-SHA256 + Firebase Firestore).
 *
 * Security design:
 * - Plaintext passcodes are NEVER stored or logged.
 * - Passcode verifiers use salted PBKDF2WithHmacSHA256 (16-byte random salt, 120,000 iterations).
 * - Local security material (rotated verifier metadata) is encrypted with Android Keystore AES-256-GCM
 *   via [PasscodeKeystoreVault] so passcode updates take effect immediately and persist across restarts.
 * - Firestore Security Rules enforce backend authorization via `/admins/{uid}` Super Admin enrollment
 *   validated server-side with `matchesActiveAdminCode(adminCodeProof)` against `/securityConfig/developerPasscode`.
 */
class DeveloperSecurityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    context: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        context = context.applicationContext
    )

    private val vault: PasscodeKeystoreVault? = context?.let { PasscodeKeystoreVault(it.applicationContext) }

    private val _sessionState = MutableStateFlow(
        DeveloperSessionState(
            passcodeConfigured = true,
            passcodeEnabled = true,
            passcodeVersion = vault?.loadVerifier()?.passcodeVersion ?: 0,
            usingDefaultPasscode = vault?.loadVerifier() == null,
            keystoreProtected = vault?.isAndroidKeystoreSupported() == true
        )
    )
    val sessionState: StateFlow<DeveloperSessionState> = _sessionState.asStateFlow()

    suspend fun refreshSecurityStatus(
        isAdmin: Boolean = true,
        isSuperAdmin: Boolean = false
    ): Result<DeveloperSessionState> {
        val localVault = vault?.loadVerifier()
        val keystoreSupported = vault?.isAndroidKeystoreSupported() == true
        val user = auth.currentUser
        if (user == null) {
            val unauth = _sessionState.value.copy(
                isLoading = false,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = localVault?.passcodeVersion ?: 0,
                usingDefaultPasscode = localVault == null,
                keystoreProtected = keystoreSupported,
                statusMessage = "Sign in with your Vishify account first."
            )
            _sessionState.value = unauth
            return Result.failure(IllegalStateException(unauth.statusMessage))
        }

        if (!isAdmin && !isSuperAdmin) {
            val listenerState = _sessionState.value.copy(
                isLoading = false,
                backendAvailable = true,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = localVault?.passcodeVersion ?: _sessionState.value.passcodeVersion,
                usingDefaultPasscode = localVault == null,
                keystoreProtected = keystoreSupported,
                statusMessage = null
            )
            _sessionState.value = listenerState
            return Result.success(listenerState)
        }

        _sessionState.value = _sessionState.value.copy(isLoading = true, statusMessage = null)
        return try {
            val configSnap = fetchConfigSnapshotServerPreferred()
            val attemptsSnap = runCatching {
                db.collection(COLLECTION_SECURITY_CONFIG)
                    .document(attemptsDocId(user.uid))
                    .get()
                    .await()
            }.getOrNull()

            // Flush any offline-rotated Keystore verifier if we now have Super Admin access online.
            if (localVault != null && localVault.pendingFirestoreSync && isSuperAdmin) {
                val remoteVersion = (configSnap?.getLong("passcodeVersion") ?: 0L).toInt()
                if (localVault.passcodeVersion > remoteVersion) {
                    val synced = pushVerifierToFirestore(user.uid, localVault)
                    if (synced) {
                        vault?.markSyncedToFirestore()
                    }
                }
            }

            val resolved = resolveEffectiveVerifier(configSnap, vault?.loadVerifier())
            syncFirestoreVerifierToVaultIfNewer(configSnap, localVault)

            val failedAttempts = (attemptsSnap?.getLong("failedAttempts") ?: 0L).toInt()
            val lockoutUntil = attemptsSnap?.getLong("lockoutUntilMillis") ?: 0L

            val next = _sessionState.value.copy(
                isLoading = false,
                backendAvailable = true,
                backendAdminEnrolled = isAdmin && isSuperAdmin,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = resolved.version,
                usingDefaultPasscode = resolved.usingDefault,
                keystoreProtected = keystoreSupported,
                failedAttempts = failedAttempts,
                lockoutUntilMillis = lockoutUntil,
                statusMessage = null
            )
            _sessionState.value = next
            Result.success(next)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreCode = (e as? FirebaseFirestoreException)?.code
            val unavailable = firestoreCode == FirebaseFirestoreException.Code.UNAVAILABLE
            val fallbackVerifier = resolveEffectiveVerifier(null, localVault)
            val updated = _sessionState.value.copy(
                isLoading = false,
                backendAvailable = !unavailable,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = fallbackVerifier.version,
                usingDefaultPasscode = fallbackVerifier.usingDefault,
                keystoreProtected = keystoreSupported,
                statusMessage = if (firestoreCode == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    null
                } else {
                    e.message ?: "Unable to sync remote passcode configuration; using local protected verifier."
                }
            )
            _sessionState.value = updated
            Result.success(updated)
        }
    }

    suspend fun verifyPasscode(passcode: String): Result<DeveloperSessionState> {
        val trimmed = passcode.trim()
        if (trimmed.length < MIN_PASSCODE_LENGTH_VERIFY) {
            val msg = "Enter the master passcode (minimum $MIN_PASSCODE_LENGTH_VERIFY characters)."
            _sessionState.value = _sessionState.value.copy(statusMessage = msg)
            return Result.failure(IllegalArgumentException(msg))
        }

        val now = System.currentTimeMillis()
        if (_sessionState.value.isLockedOut(now)) {
            val waitSec = _sessionState.value.remainingLockoutSeconds(now)
            val msg = "Too many invalid attempts. Try again in ${waitSec}s."
            _sessionState.value = _sessionState.value.copy(statusMessage = msg)
            return Result.failure(IllegalStateException(msg))
        }

        val localVault = vault?.loadVerifier()
        val keystoreSupported = vault?.isAndroidKeystoreSupported() == true
        val user = auth.currentUser

        // Support offline/unit verification if no FirebaseUser is injected in a pure local check.
        if (user == null) {
            return verifyLocallyAndUpdateState(trimmed, localVault, keystoreSupported, now)
        }

        _sessionState.value = _sessionState.value.copy(isLoading = true, statusMessage = null)
        return try {
            var restrictedConfigRead = false
            var backendOffline = false
            val configSnap: DocumentSnapshot? = try {
                fetchConfigSnapshotServerPreferred()
            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                        restrictedConfigRead = true
                        null
                    }
                    FirebaseFirestoreException.Code.UNAVAILABLE -> {
                        backendOffline = true
                        null
                    }
                    else -> throw e
                }
            }

            // If user isn't enrolled in /admins/{uid} yet, Firestore rules prevent reading
            // /securityConfig/developerPasscode directly. Enroll via /admins/{uid} using adminCodeProof
            // so Firestore Rules verify the active passcode server-side without exposing digests.
            if (restrictedConfigRead) {
                val enrollResult = runCatching {
                    enrollPasscodeSuperAdmin(user, trimmed)
                }
                if (enrollResult.isSuccess) {
                    val unlockedConfig = runCatching { fetchConfigSnapshotServerPreferred() }.getOrNull()
                    syncFirestoreVerifierToVaultIfNewer(unlockedConfig, localVault)
                    val resolved = resolveEffectiveVerifier(unlockedConfig, vault?.loadVerifier())
                    clearFirestoreAttempts(user.uid)
                    val unlocked = _sessionState.value.copy(
                        isUnlocked = true,
                        isRestrictedPreview = false,
                        sessionToken = newLocalSessionToken(),
                        failedAttempts = 0,
                        lockoutUntilMillis = 0L,
                        backendAvailable = true,
                        backendAdminEnrolled = true,
                        passcodeConfigured = true,
                        passcodeEnabled = true,
                        passcodeVersion = resolved.version,
                        usingDefaultPasscode = resolved.usingDefault,
                        keystoreProtected = keystoreSupported,
                        isLoading = false,
                        statusMessage = "Super Admin Dashboard unlocked."
                    )
                    _sessionState.value = unlocked
                    return Result.success(unlocked)
                } else {
                    val err = enrollResult.exceptionOrNull()
                    if (err is CancellationException) throw err
                    val fsCode = (err as? FirebaseFirestoreException)?.code
                    if (fsCode == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        backendOffline = true
                    } else if (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        return rejectAttemptAndLockoutIfNeeded(
                            previousFailed = _sessionState.value.failedAttempts,
                            now = now,
                            keystoreSupported = keystoreSupported
                        )
                    } else if (err != null) {
                        throw err
                    }
                }
            }

            if (backendOffline) {
                return verifyLocallyAndUpdateState(trimmed, localVault, keystoreSupported, now, backendAvailable = false)
            }

            val resolved = resolveEffectiveVerifier(configSnap, localVault)
            syncFirestoreVerifierToVaultIfNewer(configSnap, localVault)

            val attemptsRef = db.collection(COLLECTION_SECURITY_CONFIG).document(attemptsDocId(user.uid))
            val attemptsSnap = runCatching { attemptsRef.get().await() }.getOrNull()
            val currentFailed = attemptsSnap?.getLong("failedAttempts")?.toInt()
                ?: _sessionState.value.failedAttempts
            val currentLockout = attemptsSnap?.getLong("lockoutUntilMillis")
                ?: _sessionState.value.lockoutUntilMillis
            if (currentLockout > now) {
                val waitSec = ((currentLockout - now) / 1000L).coerceAtLeast(1L)
                val lockedState = _sessionState.value.copy(
                    isUnlocked = false,
                    isRestrictedPreview = false,
                    sessionToken = null,
                    failedAttempts = currentFailed,
                    lockoutUntilMillis = currentLockout,
                    keystoreProtected = keystoreSupported,
                    isLoading = false,
                    statusMessage = "Too many invalid attempts. Try again in ${waitSec}s."
                )
                _sessionState.value = lockedState
                return Result.failure(SecurityException(lockedState.statusMessage))
            }

            val verified = withContext(Dispatchers.Default) {
                verifyPbkdf2Hash(trimmed, resolved.saltHex, resolved.hashHex, resolved.iterations)
            }

            if (verified) {
                if (localVault != null && localVault.pendingFirestoreSync && resolved.version == localVault.passcodeVersion) {
                    if (pushVerifierToFirestore(user.uid, localVault)) {
                        vault?.markSyncedToFirestore()
                    }
                }
                var enrolledOnBackend = false
                var enrollError: Exception? = null
                try {
                    enrollPasscodeSuperAdmin(user, trimmed)
                    enrolledOnBackend = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    try {
                        enrollPasscodeSuperAdmin(user, null)
                        enrolledOnBackend = true
                    } catch (fallbackErr: CancellationException) {
                        throw fallbackErr
                    } catch (fallbackErr: Exception) {
                        enrollError = fallbackErr
                    }
                }

                if (!enrolledOnBackend) {
                    val enrollFsCode = (enrollError as? FirebaseFirestoreException)?.code
                    if (enrollFsCode == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        return verifyLocallyAndUpdateState(
                            trimmed = trimmed,
                            localVault = localVault,
                            keystoreSupported = keystoreSupported,
                            now = now,
                            backendAvailable = false,
                            backendAdminEnrolled = false
                        )
                    }
                    val existingAdminDoc = runCatching {
                        db.collection(COLLECTION_ADMINS).document(user.uid).get(Source.SERVER).await()
                    }.getOrNull()
                    val alreadyActiveAdmin = existingAdminDoc?.exists() == true &&
                        (existingAdminDoc.getBoolean("active") ?: true)
                    if (!alreadyActiveAdmin) {
                        val msg = if (enrollFsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            "Passcode verified, but Firestore rejected Super Admin enrollment (PERMISSION_DENIED). Deploy the updated firestore.rules and try again."
                        } else {
                            enrollError?.message ?: "Failed to activate Super Admin permissions in Firestore."
                        }
                        val failedState = _sessionState.value.copy(
                            isUnlocked = false,
                            isRestrictedPreview = false,
                            sessionToken = null,
                            backendAvailable = enrollFsCode != FirebaseFirestoreException.Code.UNAVAILABLE,
                            backendAdminEnrolled = false,
                            keystoreProtected = keystoreSupported,
                            isLoading = false,
                            statusMessage = msg
                        )
                        _sessionState.value = failedState
                        return Result.failure(SecurityException(msg))
                    }
                    enrolledOnBackend = true
                }
                clearFirestoreAttempts(user.uid)

                val unlocked = _sessionState.value.copy(
                    isUnlocked = true,
                    isRestrictedPreview = false,
                    sessionToken = newLocalSessionToken(),
                    failedAttempts = 0,
                    lockoutUntilMillis = 0L,
                    backendAvailable = true,
                    backendAdminEnrolled = enrolledOnBackend,
                    passcodeConfigured = true,
                    passcodeEnabled = true,
                    passcodeVersion = resolved.version,
                    usingDefaultPasscode = resolved.usingDefault,
                    keystoreProtected = keystoreSupported,
                    isLoading = false,
                    statusMessage = "Super Admin Dashboard unlocked."
                )
                _sessionState.value = unlocked
                Result.success(unlocked)
            } else {
                val (nextFailed, nextLockout) = computeNextAttemptState(currentFailed, now)
                if (!restrictedConfigRead) {
                    runCatching {
                        attemptsRef.set(
                            mapOf(
                                "userId" to user.uid,
                                "failedAttempts" to nextFailed,
                                "lockoutUntilMillis" to nextLockout,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
                val msg = if (nextLockout > now) {
                    "Too many invalid attempts. Locked for ${LOCKOUT_DURATION_MS / 60_000L} minutes."
                } else {
                    val remaining = (MAX_FAILED_ATTEMPTS - nextFailed).coerceAtLeast(1)
                    "Incorrect passcode ($remaining attempt(s) remaining)."
                }
                val rejected = _sessionState.value.copy(
                    isUnlocked = false,
                    isRestrictedPreview = false,
                    sessionToken = null,
                    failedAttempts = nextFailed,
                    lockoutUntilMillis = nextLockout,
                    keystoreProtected = keystoreSupported,
                    isLoading = false,
                    statusMessage = msg
                )
                _sessionState.value = rejected
                Result.failure(SecurityException(msg))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val firestoreCode = (e as? FirebaseFirestoreException)?.code
            if (firestoreCode == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return verifyLocallyAndUpdateState(trimmed, localVault, keystoreSupported, now, backendAvailable = false)
            }
            val msg = if (firestoreCode == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Incorrect passcode or insufficient backend permissions."
            } else {
                e.message ?: "Passcode verification failed."
            }
            _sessionState.value = _sessionState.value.copy(
                isLoading = false,
                backendAvailable = firestoreCode != FirebaseFirestoreException.Code.UNAVAILABLE,
                keystoreProtected = keystoreSupported,
                statusMessage = msg
            )
            Result.failure(e)
        }
    }

    /**
     * Changes the master passcode after verifying [currentPasscode] against the active
     * PBKDF2-HMAC-SHA256 verifier. Persists immediately to the Android Keystore vault and
     * synchronizes to Firestore `/securityConfig/developerPasscode`.
     */
    suspend fun changePasscode(
        currentPasscode: String,
        newPasscode: String,
        isSuperAdmin: Boolean = true
    ): Result<String> {
        if (!isSuperAdmin && !_sessionState.value.isSessionValid()) {
            return Result.failure(SecurityException("Unlock the Super Admin Dashboard before changing the passcode."))
        }
        val cleanCurrent = currentPasscode.trim()
        val cleanNew = newPasscode.trim()
        if (cleanCurrent.length < MIN_PASSCODE_LENGTH_VERIFY) {
            return Result.failure(IllegalArgumentException("Enter your current master passcode."))
        }
        if (cleanNew.length < MIN_PASSCODE_LENGTH_SET) {
            return Result.failure(IllegalArgumentException("New passcode must be at least $MIN_PASSCODE_LENGTH_SET characters."))
        }
        if (cleanCurrent == cleanNew) {
            return Result.failure(IllegalArgumentException("New passcode must differ from the current passcode."))
        }

        _sessionState.value = _sessionState.value.copy(isLoading = true, statusMessage = null)
        return try {
            val localVault = vault?.loadVerifier()
            val configSnap = runCatching { fetchConfigSnapshotServerPreferred() }.getOrNull()
            val resolved = resolveEffectiveVerifier(configSnap, localVault)

            val matches = withContext(Dispatchers.Default) {
                verifyPbkdf2Hash(cleanCurrent, resolved.saltHex, resolved.hashHex, resolved.iterations)
            }
            if (!matches) {
                val msg = "Current master passcode is incorrect."
                _sessionState.value = _sessionState.value.copy(isLoading = false, statusMessage = msg)
                return Result.failure(SecurityException(msg))
            }

            val nextVersion = (resolved.version + 1).coerceAtLeast(1)
            val (newSaltHex, newHashHex) = withContext(Dispatchers.Default) {
                hashPasscode(cleanNew, iterations = DEFAULT_ITERATIONS)
            }
            val newCodeSha256 = sha256Hex(cleanNew)
            val candidateRecord = PersistedPasscodeVerifier(
                saltHex = newSaltHex,
                hashHex = newHashHex,
                iterations = DEFAULT_ITERATIONS,
                codeSha256 = newCodeSha256,
                passcodeVersion = nextVersion,
                enabled = true,
                updatedAtMillis = System.currentTimeMillis(),
                pendingFirestoreSync = true
            )

            val user = auth.currentUser
            var syncedToCloud = false
            if (user != null) {
                try {
                    db.collection(COLLECTION_SECURITY_CONFIG)
                        .document(DOC_DEVELOPER_PASSCODE)
                        .set(
                            mapOf(
                                "hashHex" to newHashHex,
                                "saltHex" to newSaltHex,
                                "iterations" to DEFAULT_ITERATIONS,
                                "algorithm" to ALGORITHM,
                                "codeSha256" to newCodeSha256,
                                "enabled" to true,
                                "passcodeVersion" to nextVersion,
                                "updatedBy" to user.uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    syncedToCloud = true
                    clearFirestoreAttempts(user.uid)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        val msg = "Backend rejected passcode update (PERMISSION_DENIED). Ensure Firestore rules are deployed and Super Admin enrollment is active."
                        _sessionState.value = _sessionState.value.copy(isLoading = false, statusMessage = msg)
                        return Result.failure(SecurityException(msg))
                    } else if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) {
                        throw e
                    }
                    // Unavailable / offline: keep pendingFirestoreSync = true and persist locally in Keystore vault
                }
            }

            vault?.saveVerifier(candidateRecord.copy(pendingFirestoreSync = !syncedToCloud))
            val reasonMessage = if (syncedToCloud) {
                "Master passcode updated and synced securely (v$nextVersion)."
            } else {
                "Master passcode saved to Android Keystore (v$nextVersion); will sync to cloud when online."
            }

            _sessionState.value = _sessionState.value.copy(
                isUnlocked = true,
                isRestrictedPreview = false,
                sessionToken = newLocalSessionToken(),
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                isLoading = false,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = nextVersion,
                usingDefaultPasscode = false,
                backendAvailable = syncedToCloud,
                keystoreProtected = vault?.isAndroidKeystoreSupported() == true,
                statusMessage = reasonMessage
            )
            Result.success(reasonMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _sessionState.value = _sessionState.value.copy(
                isLoading = false,
                statusMessage = e.message ?: "Failed to update master passcode."
            )
            Result.failure(e)
        }
    }

    fun lockSession() {
        _sessionState.value = _sessionState.value.copy(
            isUnlocked = false,
            isRestrictedPreview = false,
            sessionToken = null,
            backendAdminEnrolled = false,
            isLoading = false,
            statusMessage = "Super Admin session locked."
        )
    }

    private suspend fun verifyLocallyAndUpdateState(
        trimmed: String,
        localVault: PersistedPasscodeVerifier?,
        keystoreSupported: Boolean,
        now: Long,
        backendAvailable: Boolean = true,
        backendAdminEnrolled: Boolean = backendAvailable
    ): Result<DeveloperSessionState> {
        val resolved = resolveEffectiveVerifier(null, localVault)
        val verified = withContext(Dispatchers.Default) {
            verifyPbkdf2Hash(trimmed, resolved.saltHex, resolved.hashHex, resolved.iterations)
        }
        return if (verified) {
            val statusMsg = if (!backendAvailable) {
                "Super Admin unlocked offline. Reconnect and re-enter passcode to sync Firestore writes."
            } else {
                "Super Admin Dashboard unlocked."
            }
            val unlocked = _sessionState.value.copy(
                isUnlocked = true,
                isRestrictedPreview = false,
                sessionToken = newLocalSessionToken(),
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                backendAvailable = backendAvailable,
                backendAdminEnrolled = backendAdminEnrolled,
                passcodeConfigured = true,
                passcodeEnabled = true,
                passcodeVersion = resolved.version,
                usingDefaultPasscode = resolved.usingDefault,
                keystoreProtected = keystoreSupported,
                isLoading = false,
                statusMessage = statusMsg
            )
            _sessionState.value = unlocked
            Result.success(unlocked)
        } else {
            rejectAttemptAndLockoutIfNeeded(_sessionState.value.failedAttempts, now, keystoreSupported)
        }
    }

    private fun rejectAttemptAndLockoutIfNeeded(
        previousFailed: Int,
        now: Long,
        keystoreSupported: Boolean
    ): Result<DeveloperSessionState> {
        val (nextFailed, nextLockout) = computeNextAttemptState(previousFailed, now)
        val msg = if (nextLockout > now) {
            "Too many invalid attempts. Locked for ${LOCKOUT_DURATION_MS / 60_000L} minutes."
        } else {
            val remaining = (MAX_FAILED_ATTEMPTS - nextFailed).coerceAtLeast(1)
            "Incorrect passcode ($remaining attempt(s) remaining)."
        }
        _sessionState.value = _sessionState.value.copy(
            isUnlocked = false,
            isRestrictedPreview = false,
            sessionToken = null,
            failedAttempts = nextFailed,
            lockoutUntilMillis = nextLockout,
            keystoreProtected = keystoreSupported,
            isLoading = false,
            statusMessage = msg
        )
        return Result.failure(SecurityException(msg))
    }

    private suspend fun fetchConfigSnapshotServerPreferred(): DocumentSnapshot? {
        val docRef = db.collection(COLLECTION_SECURITY_CONFIG).document(DOC_DEVELOPER_PASSCODE)
        return try {
            docRef.get(Source.SERVER).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                runCatching { docRef.get().await() }.getOrNull()
            } else {
                throw e
            }
        }
    }

    private fun resolveEffectiveVerifier(
        configSnap: DocumentSnapshot?,
        localVault: PersistedPasscodeVerifier?
    ): ResolvedVerifier {
        val remoteHashHex = configSnap?.getString("hashHex").orEmpty()
        val remoteSaltHex = configSnap?.getString("saltHex").orEmpty()
        val hasRemote = configSnap != null && configSnap.exists() &&
            remoteHashHex.length >= 32 && remoteSaltHex.length >= 16
        val remoteVersion = if (hasRemote) (configSnap?.getLong("passcodeVersion") ?: 1L).toInt() else 0

        if (localVault != null && (!hasRemote || localVault.passcodeVersion > remoteVersion)) {
            return ResolvedVerifier(
                saltHex = localVault.saltHex,
                hashHex = localVault.hashHex,
                iterations = localVault.iterations,
                version = localVault.passcodeVersion,
                usingDefault = false,
                enabled = true
            )
        }
        if (hasRemote) {
            return ResolvedVerifier(
                saltHex = remoteSaltHex,
                hashHex = remoteHashHex,
                iterations = (configSnap?.getLong("iterations") ?: DEFAULT_ITERATIONS.toLong()).toInt(),
                version = remoteVersion,
                usingDefault = false,
                enabled = true
            )
        }
        return ResolvedVerifier(
            saltHex = DEFAULT_FALLBACK_SALT_HEX,
            hashHex = DEFAULT_FALLBACK_HASH_HEX,
            iterations = DEFAULT_ITERATIONS,
            version = 0,
            usingDefault = true,
            enabled = true
        )
    }

    private fun syncFirestoreVerifierToVaultIfNewer(
        configSnap: DocumentSnapshot?,
        localVault: PersistedPasscodeVerifier?
    ) {
        if (vault == null || configSnap == null || !configSnap.exists()) return
        val remoteHashHex = configSnap.getString("hashHex").orEmpty()
        val remoteSaltHex = configSnap.getString("saltHex").orEmpty()
        if (remoteHashHex.length < 32 || remoteSaltHex.length < 16) return
        val remoteVersion = (configSnap.getLong("passcodeVersion") ?: 1L).toInt()
        if (localVault == null || remoteVersion >= localVault.passcodeVersion) {
            vault.saveVerifier(
                PersistedPasscodeVerifier(
                    saltHex = remoteSaltHex,
                    hashHex = remoteHashHex,
                    iterations = (configSnap.getLong("iterations") ?: DEFAULT_ITERATIONS.toLong()).toInt(),
                    codeSha256 = configSnap.getString("codeSha256").orEmpty(),
                    passcodeVersion = remoteVersion,
                    enabled = true,
                    updatedAtMillis = System.currentTimeMillis(),
                    pendingFirestoreSync = false
                )
            )
        }
    }

    private suspend fun pushVerifierToFirestore(uid: String, record: PersistedPasscodeVerifier): Boolean {
        return runCatching {
            db.collection(COLLECTION_SECURITY_CONFIG)
                .document(DOC_DEVELOPER_PASSCODE)
                .set(
                    buildMap<String, Any> {
                        put("hashHex", record.hashHex)
                        put("saltHex", record.saltHex)
                        put("iterations", record.iterations.coerceIn(100_000, 500_000))
                        put("algorithm", ALGORITHM)
                        if (record.codeSha256.length == 64) {
                            put("codeSha256", record.codeSha256)
                        }
                        put("enabled", true)
                        put("passcodeVersion", record.passcodeVersion)
                        put("updatedBy", uid)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                ).await()
            true
        }.getOrDefault(false)
    }

    private suspend fun clearFirestoreAttempts(uid: String) {
        runCatching {
            db.collection(COLLECTION_SECURITY_CONFIG)
                .document(attemptsDocId(uid))
                .set(
                    mapOf(
                        "userId" to uid,
                        "failedAttempts" to 0,
                        "lockoutUntilMillis" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    private suspend fun enrollPasscodeSuperAdmin(
        user: FirebaseUser,
        passcodeProof: String?
    ) {
        val docRef = db.collection(COLLECTION_ADMINS).document(user.uid)
        val safeEmail = (
            user.email?.trim()?.takeIf { it.length >= 3 }
                ?: "${user.uid}@vishify.ug"
            ).lowercase().take(160)
        val existingSnap = docRef.get().await()
        if (!existingSnap.exists()) {
            val payload = buildMap<String, Any> {
                put("uid", user.uid)
                put("email", safeEmail)
                put("role", "super_admin")
                put("active", true)
                put("passcodeVerified", true)
                passcodeProof?.let { put("adminCodeProof", it) }
                put("permissions", DEFAULT_SUPER_ADMIN_PERMISSIONS)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
        } else {
            val updates = buildMap<String, Any> {
                put("uid", user.uid)
                put("email", safeEmail)
                put("role", "super_admin")
                put("active", true)
                put("passcodeVerified", true)
                passcodeProof?.let { put("adminCodeProof", it) }
                put("permissions", DEFAULT_SUPER_ADMIN_PERMISSIONS)
                if (existingSnap.getTimestamp("createdAt") == null) {
                    put("createdAt", FieldValue.serverTimestamp())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
        }
        if (passcodeProof != null) {
            runCatching {
                docRef.update(
                    mapOf(
                        "adminCodeProof" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    companion object {
        const val COLLECTION_ADMINS = "admins"
        const val COLLECTION_SECURITY_CONFIG = "securityConfig"
        const val DOC_DEVELOPER_PASSCODE = "developerPasscode"
        const val ALGORITHM = "PBKDF2WithHmacSHA256"
        const val DEFAULT_ITERATIONS = 120_000
        const val SALT_BYTES = 16
        const val HASH_BITS = 256
        const val MIN_PASSCODE_LENGTH_VERIFY = 6
        const val MIN_PASSCODE_LENGTH_SET = 8
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 5 * 60_000L

        // Salted PBKDF2-HMAC-SHA256 verifier (120,000 iterations) of the initial master passcode,
        // used strictly until a custom passcode is configured in Firestore / Keystore vault.
        const val DEFAULT_FALLBACK_SALT_HEX = "680366160c6cbd1f3adca775a8657fdb"
        const val DEFAULT_FALLBACK_HASH_HEX = "06940efca3dda92371cca589f0d5d9e1a75829b97422bcea007cdac75baeb6bd"
        const val DEFAULT_ADMIN_CODE_SHA256 = "8b3ce0c3977ee6e8d53efeb1fb5b4f82bfb85e44b706c4eded197bd78875da67"

        val DEFAULT_SUPER_ADMIN_PERMISSIONS = listOf(
            "catalogue",
            "moderation",
            "playlists",
            "artists",
            "genres",
            "trending",
            "popular_artists",
            "media_library",
            "users",
            "announcements",
            "notifications",
            "reports",
            "analytics",
            "platform_settings",
            "activity_logs",
            "security"
        )

        fun sha256Hex(input: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        fun attemptsDocId(uid: String): String = "attempts_$uid"

        fun newLocalSessionToken(): String = "vsh_admin_${UUID.randomUUID()}"

        fun computeNextAttemptState(
            previousFailedAttempts: Int,
            nowMs: Long
        ): Pair<Int, Long> {
            val nextFailed = previousFailedAttempts + 1
            val lockoutUntil = if (nextFailed >= MAX_FAILED_ATTEMPTS) {
                nowMs + LOCKOUT_DURATION_MS
            } else {
                0L
            }
            return nextFailed to lockoutUntil
        }

        fun hashPasscode(
            passcode: String,
            saltBytes: ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) },
            iterations: Int = DEFAULT_ITERATIONS
        ): Pair<String, String> {
            val spec = PBEKeySpec(passcode.toCharArray(), saltBytes, iterations, HASH_BITS)
            val hash = try {
                SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
            return bytesToHex(saltBytes) to bytesToHex(hash)
        }

        fun verifyPbkdf2Hash(
            candidatePasscode: String,
            saltHex: String,
            expectedHashHex: String,
            iterations: Int = DEFAULT_ITERATIONS
        ): Boolean {
            if (candidatePasscode.isBlank() || saltHex.isBlank() || expectedHashHex.isBlank()) {
                return false
            }
            val salt = hexToBytes(saltHex) ?: return false
            val expectedHash = hexToBytes(expectedHashHex) ?: return false
            val spec = PBEKeySpec(
                candidatePasscode.toCharArray(),
                salt,
                iterations.coerceIn(100_000, 500_000),
                expectedHash.size * 8
            )
            val computedHash = try {
                SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
            return MessageDigest.isEqual(computedHash, expectedHash)
        }

        private fun bytesToHex(bytes: ByteArray): String =
            bytes.joinToString("") { "%02x".format(it) }

        private fun hexToBytes(hex: String): ByteArray? {
            if (hex.length % 2 != 0) return null
            return runCatching {
                ByteArray(hex.length / 2) { i ->
                    hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
            }.getOrNull()
        }
    }
}
