package com.example.ads

import com.example.data.local.SettingsDataStore
import com.example.data.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface RewardEntitlementStore {
    val creditsFlow: Flow<Int>
    suspend fun getCredits(): Int
    suspend fun grantCredit(): Int
    suspend fun consumeCredit(): Boolean
}

class DataStoreRewardEntitlementStore(
    private val settingsDataStore: SettingsDataStore
) : RewardEntitlementStore {
    override val creditsFlow: Flow<Int> = settingsDataStore.rewardedDownloadCreditsFlow

    override suspend fun getCredits(): Int = settingsDataStore.rewardedDownloadCreditsFlow.first()

    override suspend fun grantCredit(): Int = settingsDataStore.grantRewardedDownloadCredit()

    override suspend fun consumeCredit(): Boolean = settingsDataStore.consumeRewardedDownloadCredit()
}

sealed interface GrantOutcome {
    data class Granted(val creditsAvailable: Int) : GrantOutcome
    data class DuplicateIgnored(val creditsAvailable: Int) : GrantOutcome
    data object Rejected : GrantOutcome
}

sealed interface RewardedDownloadExecution<out T> {
    data class Succeeded<T>(val value: T, val creditConsumed: Boolean) : RewardedDownloadExecution<T>
    data class Failed(val error: Throwable, val creditPreserved: Boolean = true) : RewardedDownloadExecution<Nothing>
    data object NoCreditAvailable : RewardedDownloadExecution<Nothing>
    data object DownloadAlreadyInProgress : RewardedDownloadExecution<Nothing>
}

class RewardedDownloadManager(
    private val store: RewardEntitlementStore
) {
    private val grantMutex = Mutex()
    private val downloadMutex = Mutex()
    private val processedShowSessions = LinkedHashSet<String>()

    val creditsFlow: Flow<Int> = store.creditsFlow

    suspend fun getAvailableCredits(): Int = store.getCredits()

    suspend fun hasDownloadEntitlement(): Boolean = store.getCredits() > 0

    suspend fun grantRewardForCompletedVideo(showSessionId: String): GrantOutcome {
        val cleanSessionId = showSessionId.trim()
        if (cleanSessionId.isEmpty()) return GrantOutcome.Rejected
        return grantMutex.withLock {
            if (!processedShowSessions.add(cleanSessionId)) {
                return@withLock GrantOutcome.DuplicateIgnored(store.getCredits())
            }
            if (processedShowSessions.size > MAX_TRACKED_SESSIONS) {
                val oldest = processedShowSessions.firstOrNull()
                if (oldest != null) {
                    processedShowSessions.remove(oldest)
                }
            }
            val updated = store.grantCredit()
            GrantOutcome.Granted(updated)
        }
    }

    suspend fun <T> executeWithEntitlement(
        downloadAction: suspend () -> Result<T>,
        consumeOnResult: (T) -> Boolean = { true }
    ): RewardedDownloadExecution<T> {
        if (!downloadMutex.tryLock()) {
            return RewardedDownloadExecution.DownloadAlreadyInProgress
        }
        return try {
            if (store.getCredits() <= 0) {
                return RewardedDownloadExecution.NoCreditAvailable
            }
            val result = try {
                downloadAction()
            } catch (t: Throwable) {
                return RewardedDownloadExecution.Failed(error = t, creditPreserved = true)
            }
            val value = result.getOrNull()
            if (result.isSuccess && value != null) {
                val shouldConsume = consumeOnResult(value)
                val consumed = if (shouldConsume) store.consumeCredit() else false
                RewardedDownloadExecution.Succeeded(value = value, creditConsumed = consumed)
            } else {
                val failure = result.exceptionOrNull()
                    ?: IllegalStateException("Download did not succeed.")
                RewardedDownloadExecution.Failed(error = failure, creditPreserved = true)
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    companion object {
        private const val MAX_TRACKED_SESSIONS = 64

        fun canTrackBeDownloaded(track: Track, currentUserId: String): Boolean {
            return track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)
        }
    }
}
