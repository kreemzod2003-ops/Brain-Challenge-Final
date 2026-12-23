package com.example.model

import androidx.compose.runtime.Immutable
import java.text.NumberFormat
import java.util.Locale

enum class CoinTransactionType {
    CREDIT,
    DEBIT
}

@Immutable
data class CoinTransaction(
    val id: String,
    val type: CoinTransactionType,
    val amount: Long,
    val reason: String,
    val timestampMs: Long
)

@Immutable
data class CoinWallet(
    val playerId: String,
    val balance: Long = 0L,
    val lifetimeEarned: Long = 0L,
    val lifetimeSpent: Long = 0L,
    val lastUpdatedMs: Long = 0L
) {
    fun canAfford(cost: Long): Boolean = cost >= 0L && balance >= cost

    fun formattedBalance(): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.US)
        return formatter.format(balance.coerceAtLeast(0L))
    }

    fun encode(): String {
        val safePlayerId = playerId.replace("|", "_")
        return listOf(
            ENCODING_VERSION,
            safePlayerId,
            balance.coerceAtLeast(0L).toString(),
            lifetimeEarned.coerceAtLeast(0L).toString(),
            lifetimeSpent.coerceAtLeast(0L).toString(),
            lastUpdatedMs.coerceAtLeast(0L).toString()
        ).joinToString("|")
    }

    companion object {
        private const val ENCODING_VERSION = "v1"

        fun emptyFor(playerId: String = ""): CoinWallet = CoinWallet(
            playerId = playerId,
            balance = 0L,
            lifetimeEarned = 0L,
            lifetimeSpent = 0L,
            lastUpdatedMs = 0L
        )

        fun decode(raw: String?): CoinWallet? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split("|")
            if (parts.size != 6 || parts[0] != ENCODING_VERSION) return null
            val playerId = parts[1]
            val balance = parts[2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val earned = parts[3].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val spent = parts[4].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            val updatedAt = parts[5].toLongOrNull()?.takeIf { it >= 0L } ?: return null
            return CoinWallet(
                playerId = playerId,
                balance = balance,
                lifetimeEarned = earned,
                lifetimeSpent = spent,
                lastUpdatedMs = updatedAt
            )
        }
    }
}

sealed interface CoinOperationResult {
    data class Success(
        val wallet: CoinWallet,
        val transaction: CoinTransaction
    ) : CoinOperationResult

    data class InsufficientBalance(
        val currentBalance: Long,
        val requiredAmount: Long
    ) : CoinOperationResult

    data class InvalidAmount(
        val amount: Long
    ) : CoinOperationResult
}
