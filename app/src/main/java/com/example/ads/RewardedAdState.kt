package com.example.ads

sealed interface RewardedAdState {
    data object Initializing : RewardedAdState
    data object Ready : RewardedAdState
    data object Loading : RewardedAdState
    data object AdAvailable : RewardedAdState
    data object Showing : RewardedAdState
    data class RewardEarned(
        val creditsAvailable: Int,
        val grantedAtEpochMs: Long
    ) : RewardedAdState

    data class Failed(
        val message: String,
        val isNoFill: Boolean = false
    ) : RewardedAdState

    data class NotAvailable(
        val message: String
    ) : RewardedAdState
}
