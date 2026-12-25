package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.RemoteStreakSnapshot
import com.example.data.local.ActiveRoundEntity
import com.example.data.local.PlayerProfileEntity
import com.example.data.local.RoundHistoryEntity
import com.example.model.AchievementEvaluator
import com.example.model.CategoryStatEntry
import com.example.model.CoinWallet
import com.example.model.CountryCatalog
import com.example.model.DailyLoginStreakRules
import com.example.model.FirestoreLeaderboardEntry
import com.example.model.LeaderboardPeriod
import com.example.model.LeaderboardPeriods
import com.example.model.LeaderboardPlayerRow
import com.example.model.LeaderboardSnapshot
import com.example.model.MilestoneAchievementCatalog
import com.example.model.MissionCatalog
import com.example.model.MissionPeriods
import com.example.model.MissionProgressSnapshot
import com.example.model.NameChangeResult
import com.example.model.PlayerNameValidator
import com.example.model.PlayerShopInventory
import com.example.model.PlayerStatisticsSnapshot
import com.example.model.ProfileCoverCatalog
import com.example.model.QuestionCategory
import com.example.model.ShopItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) : CloudSyncGateway {

    constructor(context: Context, auth: FirebaseAuth) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = auth
    )

    override fun currentAuthenticatedUid(): String? = auth.currentUser?.uid

    override fun isCurrentUserEmailVerified(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified
    }

    private fun requireSignedInAs(uid: String): String {
        val current = auth.currentUser?.uid
        check(!current.isNullOrBlank() && current == uid) {
            "Authenticated user does not match target uid."
        }
        return current
    }

    private fun requireVerifiedLeaderboardUser(uid: String): String {
        val current = requireSignedInAs(uid)
        check(isCurrentUserEmailVerified()) {
            "A verified email account is required for the global leaderboard."
        }
        return current
    }

    override suspend fun pullPlayerSnapshot(uid: String): Result<RemotePlayerSnapshot> {
        val userPath = "users/$uid"
        return try {
            requireSignedInAs(uid)
            val userRef = db.collection("users").document(uid)

            val userSnap = userRef.get().await()
            val remoteProfile = parseProfile(uid, userSnap)

            val historySnap = userRef.collection("question_history").get().await()
            val shownIds = LinkedHashSet<Int>()
            val answeredIds = LinkedHashSet<Int>()
            for (doc in historySnap.documents) {
                parseIntList(doc.get("questionIds")).forEach { shownIds.add(it) }
                parseIntList(doc.get("answeredIds")).forEach {
                    answeredIds.add(it)
                    shownIds.add(it)
                }
            }

            val activeSnap = userRef.collection("active_round").document(ACTIVE_ROUND_DOC_ID).get().await()
            val activeRound = parseActiveRound(uid, activeSnap)

            val roundsSnap = userRef.collection("round_history").get().await()
            val roundHistory = roundsSnap.documents.mapNotNull { parseRoundHistory(uid, it) }
                .sortedByDescending { it.roundNumber }

            Result.success(
                RemotePlayerSnapshot(
                    profile = remoteProfile,
                    shownQuestionIds = shownIds,
                    answeredQuestionIds = answeredIds,
                    activeRound = activeRound,
                    roundHistory = roundHistory
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, userPath, auth)
            Result.failure(e)
        }
    }

    override suspend fun pullCoinSnapshot(uid: String): Result<RemoteCoinSnapshot> {
        val walletPath = "users/$uid/coin_wallet/$COIN_WALLET_DOC_ID"
        return try {
            requireSignedInAs(uid)
            val userRef = db.collection("users").document(uid)
            val walletSnap = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID).get().await()
            val claimsSnap = userRef.collection("daily_coin_claims").get().await()
            val roundClaimsSnap = userRef.collection("round_coin_claims").get().await()
            val streakSnap = userRef.collection("login_streak").document(LOGIN_STREAK_DOC_ID).get().await()
            val streakClaimsSnap = userRef.collection("streak_coin_claims").get().await()
            val inventorySnap = userRef.collection("shop_inventory").document(SHOP_INVENTORY_DOC_ID).get().await()
            val achievementClaimsSnap = userRef.collection("achievement_claims").get().await()
            val missionProgressSnap = userRef.collection("mission_progress").get().await()
            val missionClaimsSnap = userRef.collection("mission_claims").get().await()

            val claimedDates = claimsSnap.documents
                .mapNotNull { doc ->
                    val date = doc.getString("dateIso") ?: doc.id
                    date.takeIf { ISO_DATE_REGEX.matches(it) }
                }
                .toSet()

            val claimedRoundNumbers = roundClaimsSnap.documents
                .mapNotNull { doc ->
                    val num = (doc.get("roundNumber") as? Number)?.toInt()
                        ?: doc.id.removePrefix("round_").toIntOrNull()
                    num?.takeIf { it in 1..MAX_ROUND_NUMBER }
                }
                .toSet()

            val streakClaimsMap = LinkedHashMap<String, Pair<Int, Long>>()
            streakClaimsSnap.documents.forEach { doc ->
                val date = doc.getString("dateIso") ?: doc.id
                val day = (doc.get("streakDay") as? Number)?.toInt() ?: 0
                val coins = (doc.get("coinsAwarded") as? Number)?.toLong() ?: 0L
                if (ISO_DATE_REGEX.matches(date) && day in 1..DailyLoginStreakRules.CYCLE_LENGTH && coins > 0L) {
                    streakClaimsMap[date] = day to coins
                }
            }

            val remoteStreak = if (streakSnap.exists() || streakClaimsMap.isNotEmpty()) {
                RemoteStreakSnapshot(
                    currentStreak = ((streakSnap.get("currentStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    longestStreak = ((streakSnap.get("longestStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    lastClaimDate = streakSnap.getString("lastClaimDate")?.takeIf { ISO_DATE_REGEX.matches(it) },
                    lastClaimDay = ((streakSnap.get("lastClaimDay") as? Number)?.toInt() ?: 0).coerceIn(0, 7),
                    claimedDates = streakClaimsMap
                )
            } else {
                null
            }

            val wallet = if (walletSnap.exists()) {
                val balance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val earned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: balance).coerceAtLeast(0L)
                val spent = ((walletSnap.get("lifetimeSpent") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val updatedAt = walletSnap.getTimestamp(
                    "updatedAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDate()?.time ?: System.currentTimeMillis()
                CoinWallet(
                    playerId = uid,
                    balance = balance,
                    lifetimeEarned = earned,
                    lifetimeSpent = spent,
                    lastUpdatedMs = updatedAt
                )
            } else {
                null
            }

            val remoteInventory = if (inventorySnap.exists()) {
                val ownedRaw = inventorySnap.get("ownedItemIds") as? List<*>
                val ownedIds = ownedRaw?.mapNotNull { it as? String }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
                val invUpdatedAt = inventorySnap.getTimestamp(
                    "updatedAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDate()?.time ?: System.currentTimeMillis()
                PlayerShopInventory(
                    playerId = uid,
                    hintCount = ((inventorySnap.get("hintCount") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    removeTwoCount = ((inventorySnap.get("removeTwoCount") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    extraTimeCount = ((inventorySnap.get("extraTimeCount") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    ownedItemIds = ownedIds,
                    equippedAvatarId = inventorySnap.getString("equippedAvatarId")?.takeIf { it in ownedIds },
                    equippedFrameId = inventorySnap.getString("equippedFrameId")?.takeIf { it in ownedIds },
                    equippedTitleId = inventorySnap.getString("equippedTitleId")?.takeIf { it in ownedIds },
                    equippedBannerId = inventorySnap.getString("equippedBannerId")?.takeIf { it in ownedIds },
                    updatedAtMs = invUpdatedAt
                )
            } else {
                null
            }

            val claimedAchievements = LinkedHashMap<String, Long>()
            achievementClaimsSnap.documents.forEach { doc ->
                val achId = doc.getString("achievementId") ?: doc.id
                if (MilestoneAchievementCatalog.findById(achId) != null) {
                    val claimedAt = doc.getTimestamp(
                        "claimedAt",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.toDate()?.time ?: System.currentTimeMillis()
                    claimedAchievements[achId] = claimedAt
                }
            }

            val missionProgressList = missionProgressSnap.documents.mapNotNull { doc ->
                val periodId = doc.getString("periodId") ?: doc.id
                if (!MissionPeriods.isValidPeriodId(periodId)) return@mapNotNull null
                val rawCats = doc.get("answeredCategories") as? List<*>
                val categories = rawCats?.mapNotNull { it as? String }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
                MissionProgressSnapshot(
                    periodId = periodId,
                    correctAnswers = ((doc.get("correctAnswers") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    completedRounds = ((doc.get("completedRounds") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    bestStreak = ((doc.get("bestStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    dailyChallengesCompleted = ((doc.get("dailyChallengesCompleted") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    answeredCategories = categories
                )
            }

            val claimedMissionsList = missionClaimsSnap.documents.mapNotNull { doc ->
                val periodId = doc.getString("periodId") ?: return@mapNotNull null
                val missionId = doc.getString("missionId") ?: return@mapNotNull null
                val def = MissionCatalog.findById(missionId) ?: return@mapNotNull null
                if (!MissionPeriods.matchesPeriodType(periodId, def.periodType)) return@mapNotNull null
                val claimedAt = doc.getTimestamp(
                    "claimedAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDate()?.time ?: System.currentTimeMillis()
                Triple(periodId, def.id, claimedAt)
            }

            Result.success(
                RemoteCoinSnapshot(
                    wallet = wallet,
                    claimedDates = claimedDates,
                    claimedRoundNumbers = claimedRoundNumbers,
                    streak = remoteStreak,
                    inventory = remoteInventory,
                    claimedAchievements = claimedAchievements,
                    missionProgress = missionProgressList,
                    claimedMissions = claimedMissionsList
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, walletPath, auth)
            Result.failure(e)
        }
    }

    override suspend fun claimDailyChallengeCoins(uid: String, dateIso: String): Result<Boolean> {
        if (!ISO_DATE_REGEX.matches(dateIso)) {
            return Result.failure(IllegalArgumentException("Invalid ISO date: $dateIso"))
        }
        val userRef = db.collection("users").document(uid)
        val claimRef = userRef.collection("daily_coin_claims").document(dateIso)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val awarded = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingClaim = tx.get(claimRef)
                if (existingClaim.exists()) {
                    return@runTransaction false
                }
                val walletSnap = tx.get(walletRef)

                // 2. ALL WRITES SECOND — strictly +5 gold coins paired with write-once claim receipt
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "dateIso" to dateIso,
                        "coinsAwarded" to DAILY_CHALLENGE_COIN_REWARD,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (walletSnap.exists()) {
                    val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val prevEarned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to (prevBalance + DAILY_CHALLENGE_COIN_REWARD),
                            "lifetimeEarned" to (prevEarned + DAILY_CHALLENGE_COIN_REWARD),
                            "lastClaimDate" to dateIso,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to uid,
                            "balance" to DAILY_CHALLENGE_COIN_REWARD,
                            "lifetimeEarned" to DAILY_CHALLENGE_COIN_REWARD,
                            "lifetimeSpent" to 0L,
                            "lastClaimDate" to dateIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, claimRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun claimNormalRoundCoins(
        uid: String,
        roundNumber: Int,
        submissionId: String
    ): Result<Boolean> {
        if (roundNumber !in 1..MAX_ROUND_NUMBER) {
            return Result.failure(IllegalArgumentException("Invalid round number: $roundNumber"))
        }
        val safeSubmissionId = sanitizeId(submissionId) ?: "round_$roundNumber"
        val claimId = "round_$roundNumber"
        val userRef = db.collection("users").document(uid)
        val claimRef = userRef.collection("round_coin_claims").document(claimId)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val awarded = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingClaim = tx.get(claimRef)
                if (existingClaim.exists()) {
                    return@runTransaction false
                }
                val walletSnap = tx.get(walletRef)

                // 2. ALL WRITES SECOND — strictly +2 gold coins paired with write-once round receipt
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "claimId" to claimId,
                        "roundNumber" to roundNumber,
                        "submissionId" to safeSubmissionId,
                        "coinsAwarded" to NORMAL_ROUND_COIN_REWARD,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (walletSnap.exists()) {
                    val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val prevEarned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to (prevBalance + NORMAL_ROUND_COIN_REWARD),
                            "lifetimeEarned" to (prevEarned + NORMAL_ROUND_COIN_REWARD),
                            "lastClaimRef" to claimId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to uid,
                            "balance" to NORMAL_ROUND_COIN_REWARD,
                            "lifetimeEarned" to NORMAL_ROUND_COIN_REWARD,
                            "lifetimeSpent" to 0L,
                            "lastClaimRef" to claimId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, claimRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun claimDailyLoginStreak(
        uid: String,
        dateIso: String,
        streakDay: Int,
        newStreak: Int,
        longestStreak: Int
    ): Result<Boolean> {
        if (!ISO_DATE_REGEX.matches(dateIso)) {
            return Result.failure(IllegalArgumentException("Invalid ISO date: $dateIso"))
        }
        val expectedCoins = DailyLoginStreakRules.rewardCoinsForDay(streakDay)
        if (streakDay !in 1..DailyLoginStreakRules.CYCLE_LENGTH || expectedCoins <= 0L) {
            return Result.failure(IllegalArgumentException("Invalid streak day: $streakDay"))
        }
        val userRef = db.collection("users").document(uid)
        val claimRef = userRef.collection("streak_coin_claims").document(dateIso)
        val streakRef = userRef.collection("login_streak").document(LOGIN_STREAK_DOC_ID)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val awarded = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingClaim = tx.get(claimRef)
                if (existingClaim.exists()) {
                    return@runTransaction false
                }
                val streakSnap = tx.get(streakRef)
                val walletSnap = tx.get(walletRef)

                // Recompute canonical streak progression against server state so rules always pass
                val serverPrevStreak = if (streakSnap.exists()) {
                    ((streakSnap.get("currentStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
                } else 0
                val serverPrevLongest = if (streakSnap.exists()) {
                    ((streakSnap.get("longestStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
                } else 0
                val serverLastDate = if (streakSnap.exists()) streakSnap.getString("lastClaimDate") else null

                val plan = DailyLoginStreakRules.computeNextClaimPlan(
                    savedStreak = serverPrevStreak,
                    savedLongestStreak = serverPrevLongest,
                    lastClaimDate = serverLastDate,
                    todayIso = dateIso
                ) ?: return@runTransaction false

                val safeLongest = maxOf(plan.newLongestStreak, maxOf(longestStreak, plan.newStreak))

                // 2. ALL WRITES SECOND — write-once receipt + streak state + exact coin increment
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "dateIso" to dateIso,
                        "streakDay" to plan.rewardDay,
                        "coinsAwarded" to plan.rewardCoins,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (streakSnap.exists()) {
                    tx.update(
                        streakRef,
                        mapOf(
                            "currentStreak" to plan.newStreak,
                            "longestStreak" to safeLongest,
                            "lastClaimDate" to dateIso,
                            "lastClaimDay" to plan.rewardDay,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        streakRef,
                        mapOf(
                            "userId" to uid,
                            "currentStreak" to 1,
                            "longestStreak" to maxOf(1, safeLongest),
                            "lastClaimDate" to dateIso,
                            "lastClaimDay" to 1,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (walletSnap.exists()) {
                    val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val prevEarned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to (prevBalance + plan.rewardCoins),
                            "lifetimeEarned" to (prevEarned + plan.rewardCoins),
                            "lastStreakClaimDate" to dateIso,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to uid,
                            "balance" to plan.rewardCoins,
                            "lifetimeEarned" to plan.rewardCoins,
                            "lifetimeSpent" to 0L,
                            "lastStreakClaimDate" to dateIso,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, claimRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun claimAchievementReward(
        uid: String,
        achievementId: String,
        requiredCorrect: Int,
        rewardCoins: Long
    ): Result<Boolean> {
        val def = MilestoneAchievementCatalog.findById(achievementId)
            ?: return Result.failure(IllegalArgumentException("Unknown achievement: $achievementId"))
        if (def.requiredCorrectAnswers != requiredCorrect || def.rewardCoins != rewardCoins) {
            return Result.failure(IllegalArgumentException("Achievement reward mismatch: $achievementId"))
        }
        val userRef = db.collection("users").document(uid)
        val claimRef = userRef.collection("achievement_claims").document(def.id)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val awarded = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingClaim = tx.get(claimRef)
                if (existingClaim.exists()) {
                    return@runTransaction false
                }
                val profileSnap = tx.get(userRef)
                val serverTotalCorrect = ((profileSnap.get("totalCorrect") as? Number)?.toInt() ?: 0)
                if (serverTotalCorrect < def.requiredCorrectAnswers) {
                    return@runTransaction false
                }
                val walletSnap = tx.get(walletRef)

                // 2. ALL WRITES SECOND — write-once receipt + exact coin reward increment
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "achievementId" to def.id,
                        "requiredCorrect" to def.requiredCorrectAnswers,
                        "coinsAwarded" to def.rewardCoins,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (walletSnap.exists()) {
                    val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val prevEarned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to (prevBalance + def.rewardCoins),
                            "lifetimeEarned" to (prevEarned + def.rewardCoins),
                            "lastAchievementId" to def.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to uid,
                            "balance" to def.rewardCoins,
                            "lifetimeEarned" to def.rewardCoins,
                            "lifetimeSpent" to 0L,
                            "lastAchievementId" to def.id,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, claimRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushMissionProgress(
        uid: String,
        snapshot: MissionProgressSnapshot
    ): Result<Unit> {
        if (!MissionPeriods.isValidPeriodId(snapshot.periodId)) {
            return Result.failure(IllegalArgumentException("Invalid mission periodId: ${snapshot.periodId}"))
        }
        val docRef = db.collection("users").document(uid)
            .collection("mission_progress").document(snapshot.periodId)
        return try {
            requireSignedInAs(uid)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existingCats = (snap.get("answeredCategories") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.filter { it.isNotBlank() }
                    ?: emptyList()
                val mergedCats = (existingCats + snapshot.answeredCategories)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                    .take(20)
                val fields = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "periodId" to snapshot.periodId,
                    "correctAnswers" to maxOf(
                        (snap.get("correctAnswers") as? Number)?.toInt() ?: 0,
                        snapshot.correctAnswers.coerceAtLeast(0)
                    ),
                    "completedRounds" to maxOf(
                        (snap.get("completedRounds") as? Number)?.toInt() ?: 0,
                        snapshot.completedRounds.coerceAtLeast(0)
                    ),
                    "bestStreak" to maxOf(
                        (snap.get("bestStreak") as? Number)?.toInt() ?: 0,
                        snapshot.bestStreak.coerceAtLeast(0)
                    ),
                    "dailyChallengesCompleted" to maxOf(
                        (snap.get("dailyChallengesCompleted") as? Number)?.toInt() ?: 0,
                        snapshot.dailyChallengesCompleted.coerceAtLeast(0)
                    ),
                    "answeredCategories" to mergedCats,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (snap.exists()) {
                    tx.update(docRef, fields)
                } else {
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(docRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun claimMissionReward(
        uid: String,
        periodId: String,
        missionId: String
    ): Result<Boolean> {
        val def = MissionCatalog.findById(missionId)
            ?: return Result.failure(IllegalArgumentException("Unknown mission: $missionId"))
        if (!MissionPeriods.matchesPeriodType(periodId, def.periodType)) {
            return Result.failure(IllegalArgumentException("Mission period mismatch: $periodId / $missionId"))
        }
        val claimDocId = MissionPeriods.claimDocId(periodId, def.id)
        val userRef = db.collection("users").document(uid)
        val progressRef = userRef.collection("mission_progress").document(periodId)
        val claimRef = userRef.collection("mission_claims").document(claimDocId)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val awarded = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingClaim = tx.get(claimRef)
                if (existingClaim.exists()) return@runTransaction false
                val progSnap = tx.get(progressRef)
                if (!progSnap.exists()) return@runTransaction false
                val rawCats = progSnap.get("answeredCategories") as? List<*>
                val progress = MissionProgressSnapshot(
                    periodId = periodId,
                    correctAnswers = ((progSnap.get("correctAnswers") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    completedRounds = ((progSnap.get("completedRounds") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    bestStreak = ((progSnap.get("bestStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    dailyChallengesCompleted = ((progSnap.get("dailyChallengesCompleted") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                    answeredCategories = rawCats?.mapNotNull { it as? String }?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
                )
                if (progress.valueFor(def.metricType) < def.target) {
                    return@runTransaction false
                }
                val walletSnap = tx.get(walletRef)

                // 2. ALL WRITES SECOND — write-once receipt + exact coin reward increment
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "claimId" to claimDocId,
                        "periodId" to periodId,
                        "missionId" to def.id,
                        "coinsAwarded" to def.rewardCoins,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (walletSnap.exists()) {
                    val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val prevEarned = ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        walletRef,
                        mapOf(
                            "balance" to (prevBalance + def.rewardCoins),
                            "lifetimeEarned" to (prevEarned + def.rewardCoins),
                            "lastMissionClaimId" to claimDocId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to uid,
                            "balance" to def.rewardCoins,
                            "lifetimeEarned" to def.rewardCoins,
                            "lifetimeSpent" to 0L,
                            "lastMissionClaimId" to claimDocId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                true
            }.await()
            Result.success(awarded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, claimRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun purchaseShopItem(
        uid: String,
        purchaseId: String,
        item: ShopItem,
        updatedInventory: PlayerShopInventory
    ): Result<Boolean> {
        val safePurchaseId = sanitizeId(purchaseId)
            ?: return Result.failure(IllegalArgumentException("Invalid purchase ID"))
        val userRef = db.collection("users").document(uid)
        val purchaseRef = userRef.collection("shop_purchases").document(safePurchaseId)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        val inventoryRef = userRef.collection("shop_inventory").document(SHOP_INVENTORY_DOC_ID)

        return try {
            requireSignedInAs(uid)
            val completed = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingPurchase = tx.get(purchaseRef)
                if (existingPurchase.exists()) return@runTransaction false
                val walletSnap = tx.get(walletRef)
                if (!walletSnap.exists()) return@runTransaction false
                val prevBalance = ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val prevSpent = ((walletSnap.get("lifetimeSpent") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                if (prevBalance < item.priceCoins) return@runTransaction false
                if (item.hasUnlockRequirement) {
                    val userSnap = tx.get(userRef)
                    val totalCorrect = ((userSnap.get("totalCorrect") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
                    if (totalCorrect < item.requiredCorrectAnswers) return@runTransaction false
                }
                val invSnap = tx.get(inventoryRef)

                // 2. ALL WRITES SECOND — write-once purchase receipt + exact wallet debit + inventory update
                tx.set(
                    purchaseRef,
                    mapOf(
                        "userId" to uid,
                        "purchaseId" to safePurchaseId,
                        "itemId" to item.id,
                        "pricePaid" to item.priceCoins,
                        "quantity" to item.quantityGranted.coerceIn(1, 3),
                        "purchasedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    walletRef,
                    mapOf(
                        "balance" to (prevBalance - item.priceCoins),
                        "lifetimeSpent" to (prevSpent + item.priceCoins),
                        "lastPurchaseId" to safePurchaseId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val ownedList = updatedInventory.ownedItemIds.sorted().take(50)
                val invFields = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "hintCount" to updatedInventory.hintCount.coerceIn(0, 9999),
                    "removeTwoCount" to updatedInventory.removeTwoCount.coerceIn(0, 9999),
                    "extraTimeCount" to updatedInventory.extraTimeCount.coerceIn(0, 9999),
                    "ownedItemIds" to ownedList,
                    "equippedAvatarId" to updatedInventory.equippedAvatarId?.takeIf { it in ownedList },
                    "equippedFrameId" to updatedInventory.equippedFrameId?.takeIf { it in ownedList },
                    "equippedTitleId" to updatedInventory.equippedTitleId?.takeIf { it in ownedList },
                    "equippedBannerId" to updatedInventory.equippedBannerId?.takeIf { it in ownedList },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (invSnap.exists()) {
                    tx.update(inventoryRef, invFields)
                } else {
                    invFields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(inventoryRef, invFields)
                }
                true
            }.await()
            Result.success(completed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, purchaseRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushShopInventory(
        uid: String,
        inventory: PlayerShopInventory
    ): Result<Unit> {
        val inventoryRef = db.collection("users").document(uid)
            .collection("shop_inventory").document(SHOP_INVENTORY_DOC_ID)
        return try {
            requireSignedInAs(uid)
            db.runTransaction { tx ->
                val invSnap = tx.get(inventoryRef)
                val ownedList = inventory.ownedItemIds.sorted().take(50)
                val fields = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "hintCount" to inventory.hintCount.coerceIn(0, 9999),
                    "removeTwoCount" to inventory.removeTwoCount.coerceIn(0, 9999),
                    "extraTimeCount" to inventory.extraTimeCount.coerceIn(0, 9999),
                    "ownedItemIds" to ownedList,
                    "equippedAvatarId" to inventory.equippedAvatarId?.takeIf { it in ownedList },
                    "equippedFrameId" to inventory.equippedFrameId?.takeIf { it in ownedList },
                    "equippedTitleId" to inventory.equippedTitleId?.takeIf { it in ownedList },
                    "equippedBannerId" to inventory.equippedBannerId?.takeIf { it in ownedList },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (invSnap.exists()) {
                    tx.update(inventoryRef, fields)
                } else {
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(inventoryRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, inventoryRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pullPlayerStatistics(uid: String): Result<PlayerStatisticsSnapshot?> {
        val statsRef = db.collection("users").document(uid)
            .collection("statistics").document(STATISTICS_DOC_ID)
        return try {
            requireSignedInAs(uid)
            val snap = statsRef.get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(parsePlayerStatistics(snap))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, statsRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushPlayerStatistics(
        uid: String,
        snapshot: PlayerStatisticsSnapshot
    ): Result<Unit> {
        val statsRef = db.collection("users").document(uid)
            .collection("statistics").document(STATISTICS_DOC_ID)
        return try {
            requireSignedInAs(uid)
            db.runTransaction { tx ->
                val snap = tx.get(statsRef)
                val existing = if (snap.exists()) parsePlayerStatistics(snap) else null

                val mergedPlayTime = maxOf(
                    existing?.totalPlayTimeMs ?: 0L,
                    snapshot.totalPlayTimeMs.coerceAtLeast(0L)
                )
                val mergedCorrect = maxOf(
                    existing?.liveCorrectCount ?: 0,
                    snapshot.liveCorrectCount.coerceAtLeast(0)
                )
                val mergedWrong = maxOf(
                    existing?.liveWrongCount ?: 0,
                    snapshot.liveWrongCount.coerceAtLeast(0)
                )

                val mergedCategoryStats = LinkedHashMap<String, Map<String, Int>>()
                for (category in QuestionCategory.entries) {
                    val prevCat = existing?.categoryStats?.get(category)
                    val nextCat = snapshot.categoryStats[category]
                    val c = maxOf(prevCat?.correctCount ?: 0, nextCat?.correctCount?.coerceAtLeast(0) ?: 0)
                    val w = maxOf(prevCat?.wrongCount ?: 0, nextCat?.wrongCount?.coerceAtLeast(0) ?: 0)
                    if (c > 0 || w > 0 || prevCat != null || nextCat != null) {
                        mergedCategoryStats[category.name] = mapOf(
                            "correct" to c,
                            "wrong" to w
                        )
                    }
                }

                val fields = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "totalPlayTimeMs" to mergedPlayTime,
                    "liveCorrectCount" to mergedCorrect,
                    "liveWrongCount" to mergedWrong,
                    "categoryStats" to mergedCategoryStats,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (snap.exists()) {
                    tx.update(statsRef, fields)
                } else {
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(statsRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, statsRef.path, auth)
            Result.failure(e)
        }
    }

    private fun parsePlayerStatistics(snap: DocumentSnapshot): PlayerStatisticsSnapshot {
        val rawMap = snap.get("categoryStats") as? Map<*, *>
        val parsedCategories = LinkedHashMap<QuestionCategory, CategoryStatEntry>()
        rawMap?.forEach { (key, value) ->
            val keyStr = key as? String ?: return@forEach
            val category = QuestionCategory.entries.firstOrNull { it.name == keyStr } ?: return@forEach
            val entryMap = value as? Map<*, *> ?: return@forEach
            val correct = ((entryMap["correct"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val wrong = ((entryMap["wrong"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            parsedCategories[category] = CategoryStatEntry(
                category = category,
                correctCount = correct,
                wrongCount = wrong
            )
        }
        val updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: 0L
        return PlayerStatisticsSnapshot(
            totalPlayTimeMs = ((snap.get("totalPlayTimeMs") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
            liveCorrectCount = ((snap.get("liveCorrectCount") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            liveWrongCount = ((snap.get("liveWrongCount") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
            categoryStats = parsedCategories,
            updatedAtMs = updatedAt
        )
    }

    override suspend fun isUsernameAvailable(nameKey: String, currentUid: String): Result<Boolean> {
        val safeKey = sanitizeId(nameKey) ?: return Result.success(true)
        val ref = db.collection("username_reservations").document(safeKey)
        return try {
            requireSignedInAs(currentUid)
            val snap = ref.get().await()
            val available = !snap.exists() || snap.getString("userId") == currentUid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun reserveInitialUsername(
        uid: String,
        displayName: String,
        nameKey: String,
        countryCode: String?
    ): Result<Boolean> {
        val safeKey = sanitizeId(nameKey) ?: return Result.failure(IllegalArgumentException("Invalid name key"))
        val cleanName = sanitizeDisplayName(displayName)
        val cleanCountry = CountryCatalog.normalizeCode(countryCode)
        val resRef = db.collection("username_reservations").document(safeKey)
        val userRef = db.collection("users").document(uid)
        return try {
            requireSignedInAs(uid)
            val reserved = db.runTransaction { tx ->
                val resSnap = tx.get(resRef)
                if (resSnap.exists() && resSnap.getString("userId") != uid) {
                    return@runTransaction false
                }
                val userSnap = tx.get(userRef)
                val resFields = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "nameKey" to safeKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (resSnap.exists()) {
                    tx.update(resRef, mapOf("displayName" to cleanName, "updatedAt" to FieldValue.serverTimestamp()))
                } else {
                    tx.set(resRef, resFields + ("createdAt" to FieldValue.serverTimestamp()))
                }
                if (userSnap.exists()) {
                    val userFields = mutableMapOf<String, Any>(
                        "displayName" to cleanName,
                        "profileSetupCompleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanCountry != null) userFields["countryCode"] = cleanCountry
                    tx.update(userRef, userFields)
                }
                true
            }.await()
            Result.success(reserved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, resRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun changeDisplayNameWithCoins(
        uid: String,
        changeId: String,
        oldName: String,
        oldNameKey: String,
        newName: String,
        newNameKey: String
    ): Result<NameChangeResult> {
        val safeChangeId = sanitizeId(changeId) ?: return Result.failure(IllegalArgumentException("Invalid changeId"))
        val safeNewKey = sanitizeId(newNameKey) ?: return Result.failure(IllegalArgumentException("Invalid newNameKey"))
        val safeOldKey = sanitizeId(oldNameKey)
        val cleanOld = sanitizeDisplayName(oldName)
        val cleanNew = sanitizeDisplayName(newName)
        val cost = PlayerNameValidator.NAME_CHANGE_COST_COINS

        val userRef = db.collection("users").document(uid)
        val walletRef = userRef.collection("coin_wallet").document(COIN_WALLET_DOC_ID)
        val receiptRef = userRef.collection("name_changes").document(safeChangeId)
        val newResRef = db.collection("username_reservations").document(safeNewKey)
        val oldResRef = safeOldKey?.takeIf { it != safeNewKey }?.let {
            db.collection("username_reservations").document(it)
        }
        val allTimeRef = leaderboardEntryRef(LeaderboardPeriods.ALL_TIME_ID, uid)
        val weekRef = leaderboardEntryRef(LeaderboardPeriods.currentWeeklyPeriodId(), uid)
        val monthRef = leaderboardEntryRef(LeaderboardPeriods.currentMonthlyPeriodId(), uid)

        return try {
            requireSignedInAs(uid)
            val outcome = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val newResSnap = tx.get(newResRef)
                val oldResSnap = oldResRef?.let { tx.get(it) }
                val walletSnap = tx.get(walletRef)
                val userSnap = tx.get(userRef)
                val allSnap = tx.get(allTimeRef)
                val weekSnap = tx.get(weekRef)
                val monthSnap = tx.get(monthRef)

                if (newResSnap.exists() && newResSnap.getString("userId") != uid) {
                    return@runTransaction NameChangeResult.NameTaken
                }
                val currentBalance = if (walletSnap.exists()) {
                    ((walletSnap.get("balance") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                } else 0L
                val currentEarned = if (walletSnap.exists()) {
                    ((walletSnap.get("lifetimeEarned") as? Number)?.toLong() ?: currentBalance).coerceAtLeast(0L)
                } else 0L
                val currentSpent = if (walletSnap.exists()) {
                    ((walletSnap.get("lifetimeSpent") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                } else 0L

                if (currentBalance < cost) {
                    return@runTransaction NameChangeResult.InsufficientCoins(currentBalance, cost)
                }

                val nextBalance = currentBalance - cost
                val nextSpent = currentSpent + cost

                // 2. ALL WRITES SECOND
                tx.set(
                    receiptRef,
                    mapOf(
                        "userId" to uid,
                        "changeId" to safeChangeId,
                        "oldName" to cleanOld,
                        "newName" to cleanNew,
                        "nameKey" to safeNewKey,
                        "pricePaid" to cost,
                        "changedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    walletRef,
                    mapOf(
                        "balance" to nextBalance,
                        "lifetimeEarned" to currentEarned,
                        "lifetimeSpent" to nextSpent,
                        "lastNameChangeId" to safeChangeId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (newResSnap.exists()) {
                    tx.update(
                        newResRef,
                        mapOf(
                            "displayName" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        newResRef,
                        mapOf(
                            "userId" to uid,
                            "displayName" to cleanNew,
                            "nameKey" to safeNewKey,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (oldResRef != null && oldResSnap != null && oldResSnap.exists() && oldResSnap.getString("userId") == uid) {
                    tx.delete(oldResRef)
                }
                if (userSnap.exists()) {
                    tx.update(
                        userRef,
                        mapOf(
                            "displayName" to cleanNew,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                listOf(allSnap to allTimeRef, weekSnap to weekRef, monthSnap to monthRef).forEach { (snap, ref) ->
                    if (snap.exists()) {
                        tx.update(
                            ref,
                            mapOf(
                                "displayName" to cleanNew,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                NameChangeResult.Success(cleanNew, nextBalance)
            }.await()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, receiptRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushProfile(uid: String, profile: PlayerProfileEntity): Result<Unit> {
        val path = "users/$uid"
        return try {
            requireSignedInAs(uid)
            val docRef = db.collection("users").document(uid)
            val cleanName = sanitizeDisplayName(profile.displayName)
            val cleanEmail = profile.email?.trim()?.takeIf { it.isNotBlank() }?.take(160)
            val cleanPhoto = sanitizePhotoUrl(profile.photoUrl)
            val computedLevel = maxOf(
                profile.level.coerceIn(1, 500),
                AchievementEvaluator.playerLevelForXp(profile.xp)
            )

            val safeBadges = profile.unlockedBadgeIdsCsv
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(20)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val fields = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "highestRoundScore" to profile.highestRoundScore.coerceIn(0, 20000),
                    "totalScore" to profile.totalScore.coerceAtLeast(0),
                    "xp" to profile.xp.coerceAtLeast(0),
                    "level" to computedLevel,
                    "completedRounds" to profile.completedRounds.coerceAtLeast(0),
                    "currentRoundNumber" to profile.currentRoundNumber.coerceAtLeast(1),
                    "totalCorrect" to profile.totalCorrect.coerceAtLeast(0),
                    "totalWrong" to profile.totalWrong.coerceAtLeast(0),
                    "bestStreak" to profile.bestStreak.coerceAtLeast(0),
                    "bestGlobalRank" to profile.bestGlobalRank.coerceAtLeast(0),
                    "unlockedBadgeIds" to safeBadges,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail != null) fields["email"] = cleanEmail
                if (cleanPhoto != null) fields["photoUrl"] = cleanPhoto
                CountryCatalog.normalizeCode(profile.countryCode)?.let { fields["countryCode"] = it }
                if (ProfileCoverCatalog.isValidId(profile.coverId)) {
                    fields["coverId"] = profile.coverId!!
                }
                fields["profileSetupCompleted"] = profile.profileSetupCompleted

                if (snap.exists()) {
                    tx.update(docRef, fields)
                } else {
                    fields["userId"] = uid
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(docRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushQuestionHistory(
        uid: String,
        shownIds: Set<Int>,
        answeredIds: Set<Int>
    ): Result<Unit> {
        val combinedShown = shownIds + answeredIds
        if (combinedShown.isEmpty() && answeredIds.isEmpty()) return Result.success(Unit)

        val buckets = (combinedShown.map { it / BUCKET_SIZE } + answeredIds.map { it / BUCKET_SIZE })
            .distinct()
            .filter { it in 0..100 }

        var lastPath = "users/$uid/question_history"
        return try {
            requireSignedInAs(uid)
            val collectionRef = db.collection("users").document(uid).collection("question_history")

            for (bucketIdx in buckets) {
                val docId = "bucket_$bucketIdx"
                val docRef = collectionRef.document(docId)
                lastPath = docRef.path

                val newShownInBucket = combinedShown
                    .filter { it / BUCKET_SIZE == bucketIdx }
                    .sorted()
                val newAnsweredInBucket = answeredIds
                    .filter { it / BUCKET_SIZE == bucketIdx }
                    .sorted()

                db.runTransaction { tx ->
                    val snap = tx.get(docRef)
                    val existingShown = if (snap.exists()) parseIntList(snap.get("questionIds")) else emptyList()
                    val existingAnswered = if (snap.exists()) parseIntList(snap.get("answeredIds")) else emptyList()

                    val mergedShown = (existingShown + newShownInBucket + existingAnswered + newAnsweredInBucket)
                        .distinct()
                        .sorted()
                        .take(BUCKET_SIZE)
                    val mergedAnswered = (existingAnswered + newAnsweredInBucket)
                        .distinct()
                        .sorted()
                        .take(BUCKET_SIZE)

                    if (snap.exists()) {
                        tx.update(
                            docRef,
                            mapOf(
                                "questionIds" to mergedShown,
                                "answeredIds" to mergedAnswered,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "bucketIndex" to bucketIdx,
                                "questionIds" to mergedShown,
                                "answeredIds" to mergedAnswered,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    null
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, lastPath, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushActiveRound(uid: String, activeRound: ActiveRoundEntity?): Result<Unit> {
        val docRef = db.collection("users").document(uid)
            .collection("active_round").document(ACTIVE_ROUND_DOC_ID)
        return try {
            requireSignedInAs(uid)
            if (activeRound == null) {
                docRef.delete().await()
                return Result.success(Unit)
            }

            val qIds = activeRound.questionIdsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .take(10)
            if (qIds.isEmpty()) {
                docRef.delete().await()
                return Result.success(Unit)
            }

            val safeSubId = sanitizeId(activeRound.submissionId)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val fields = mutableMapOf<String, Any>(
                    "roundNumber" to activeRound.roundNumber.coerceAtLeast(1),
                    "questionIds" to qIds,
                    "currentIndex" to activeRound.currentIndex.coerceIn(0, 10),
                    "correctCount" to activeRound.correctCount.coerceIn(0, 10),
                    "wrongCount" to activeRound.wrongCount.coerceIn(0, 10),
                    "roundScore" to activeRound.roundScore.coerceIn(0, 15000),
                    "currentStreak" to activeRound.currentStreak.coerceIn(0, 10),
                    "maxRoundStreak" to activeRound.maxRoundStreak.coerceIn(0, 10),
                    "startedAtMs" to activeRound.startedAtMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeSubId != null) fields["submissionId"] = safeSubId

                if (snap.exists()) {
                    tx.update(docRef, fields)
                } else {
                    fields["userId"] = uid
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(docRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun pushRoundHistoryItem(uid: String, item: RoundHistoryEntity): Result<Unit> {
        val roundNum = item.roundNumber.coerceAtLeast(1)
        val docRef = db.collection("users").document(uid)
            .collection("round_history").document("round_$roundNum")
        return try {
            requireSignedInAs(uid)
            val safeSubId = sanitizeId(item.submissionId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val fields = mutableMapOf<String, Any>(
                    "score" to item.score.coerceIn(0, 15000),
                    "xpEarned" to item.xpEarned.coerceIn(0, 3000),
                    "durationMs" to item.durationMs.coerceIn(0L, 3600000L),
                    "correctCount" to item.correctCount.coerceIn(0, 10),
                    "wrongCount" to item.wrongCount.coerceIn(0, 10),
                    "maxStreak" to item.maxStreak.coerceIn(0, 10),
                    "difficultyLevel" to item.difficultyLevel.coerceAtLeast(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeSubId != null) fields["submissionId"] = safeSubId

                if (snap.exists()) {
                    tx.update(docRef, fields)
                } else {
                    fields["userId"] = uid
                    fields["roundNumber"] = roundNum
                    fields["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(docRef, fields)
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun submitRoundAndUpdateLeaderboards(
        uid: String,
        submission: RoundLeaderboardSubmission
    ): Result<Boolean> {
        val subId = sanitizeId(submission.submissionId)
            ?: return Result.failure(IllegalArgumentException("Invalid submissionId"))
        val submissionRef = db.collection("users").document(uid)
            .collection("round_submissions").document(subId)
        val weekKey = LeaderboardPeriods.currentWeeklyPeriodId()
        val monthKey = LeaderboardPeriods.currentMonthlyPeriodId()

        val allTimeRef = leaderboardEntryRef(LeaderboardPeriods.ALL_TIME_ID, uid)
        val weeklyRef = leaderboardEntryRef(weekKey, uid)
        val monthlyRef = leaderboardEntryRef(monthKey, uid)

        val safeScoreDelta = submission.scoreDelta.coerceIn(0, 15000)
        val safeXpDelta = submission.xpDelta.coerceIn(0, 3000)
        val safeCorrect = submission.correctCount.coerceIn(0, 10)
        val safeWrong = submission.wrongCount.coerceIn(0, 10 - safeCorrect)
        val safeDuration = submission.durationMs.coerceIn(1000L, 3600000L)
        val cleanName = sanitizeDisplayName(submission.updatedProfile.displayName)
        val cleanPhoto = sanitizePhotoUrl(submission.updatedProfile.photoUrl)
        val cleanCountry = CountryCatalog.normalizeCode(submission.updatedProfile.countryCode)
        val safeBadges = submission.badgeIds.distinct().take(20)
        val safeBestStreak = submission.updatedProfile.bestStreak.coerceAtLeast(0)
        val safeLevel = maxOf(
            submission.updatedProfile.level.coerceIn(1, 500),
            AchievementEvaluator.playerLevelForXp(submission.updatedProfile.xp)
        )

        return try {
            requireVerifiedLeaderboardUser(uid)
            val applied = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val existingSub = tx.get(submissionRef)
                if (existingSub.exists()) {
                    // Duplicate submission for this exact round -> idempotently reject double award
                    return@runTransaction false
                }
                val allTimeSnap = tx.get(allTimeRef)
                val weeklySnap = tx.get(weeklyRef)
                val monthlySnap = tx.get(monthlyRef)

                // 2. ALL WRITES SECOND
                tx.set(
                    submissionRef,
                    mapOf(
                        "userId" to uid,
                        "submissionId" to subId,
                        "roundNumber" to submission.roundNumber.coerceAtLeast(1),
                        "playMode" to submission.playMode,
                        "score" to safeScoreDelta,
                        "xpEarned" to safeXpDelta,
                        "correctCount" to safeCorrect,
                        "wrongCount" to safeWrong,
                        "durationMs" to safeDuration,
                        "weekKey" to weekKey,
                        "monthKey" to monthKey,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                writePeriodUpdate(
                    tx = tx,
                    entryRef = allTimeRef,
                    existingSnap = allTimeSnap,
                    periodId = LeaderboardPeriods.ALL_TIME_ID,
                    uid = uid,
                    displayName = cleanName,
                    photoUrl = cleanPhoto,
                    countryCode = cleanCountry,
                    scoreDelta = safeScoreDelta,
                    xpDelta = safeXpDelta,
                    fallbackInitialScore = maxOf(submission.updatedProfile.totalScore, safeScoreDelta),
                    fallbackInitialXp = maxOf(submission.updatedProfile.xp, safeXpDelta),
                    fallbackInitialRounds = maxOf(submission.updatedProfile.completedRounds, 1),
                    targetLevel = safeLevel,
                    bestStreak = safeBestStreak,
                    badgeIds = safeBadges
                )

                writePeriodUpdate(
                    tx = tx,
                    entryRef = weeklyRef,
                    existingSnap = weeklySnap,
                    periodId = weekKey,
                    uid = uid,
                    displayName = cleanName,
                    photoUrl = cleanPhoto,
                    countryCode = cleanCountry,
                    scoreDelta = safeScoreDelta,
                    xpDelta = safeXpDelta,
                    fallbackInitialScore = safeScoreDelta,
                    fallbackInitialXp = submission.updatedProfile.xp.coerceAtLeast(safeXpDelta),
                    fallbackInitialRounds = 1,
                    targetLevel = safeLevel,
                    bestStreak = safeBestStreak,
                    badgeIds = safeBadges
                )

                writePeriodUpdate(
                    tx = tx,
                    entryRef = monthlyRef,
                    existingSnap = monthlySnap,
                    periodId = monthKey,
                    uid = uid,
                    displayName = cleanName,
                    photoUrl = cleanPhoto,
                    countryCode = cleanCountry,
                    scoreDelta = safeScoreDelta,
                    xpDelta = safeXpDelta,
                    fallbackInitialScore = safeScoreDelta,
                    fallbackInitialXp = submission.updatedProfile.xp.coerceAtLeast(safeXpDelta),
                    fallbackInitialRounds = 1,
                    targetLevel = safeLevel,
                    bestStreak = safeBestStreak,
                    badgeIds = safeBadges
                )
                true
            }.await()
            Result.success(applied)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, submissionRef.path, auth)
            Result.failure(e)
        }
    }

    override suspend fun syncLeaderboardIdentity(
        uid: String,
        profile: PlayerProfileEntity,
        badgeIds: List<String>
    ): Result<Unit> {
        val allTimeRef = leaderboardEntryRef(LeaderboardPeriods.ALL_TIME_ID, uid)
        val weekRef = leaderboardEntryRef(LeaderboardPeriods.currentWeeklyPeriodId(), uid)
        val monthRef = leaderboardEntryRef(LeaderboardPeriods.currentMonthlyPeriodId(), uid)

        val cleanName = sanitizeDisplayName(profile.displayName)
        val cleanPhoto = sanitizePhotoUrl(profile.photoUrl)
        val cleanCountry = CountryCatalog.normalizeCode(profile.countryCode)
        val safeBadges = badgeIds.distinct().take(20)
        val safeLevel = maxOf(
            profile.level.coerceIn(1, 500),
            AchievementEvaluator.playerLevelForXp(profile.xp)
        )

        return try {
            requireVerifiedLeaderboardUser(uid)
            db.runTransaction { tx ->
                val allSnap = tx.get(allTimeRef)
                val weekSnap = tx.get(weekRef)
                val monthSnap = tx.get(monthRef)

                if (allSnap.exists()) {
                    val existingLevel = (allSnap.get("level") as? Number)?.toInt() ?: 1
                    val existingStreak = (allSnap.get("bestStreak") as? Number)?.toInt() ?: 0
                    val fields = mutableMapOf<String, Any>(
                        "displayName" to cleanName,
                        "level" to maxOf(existingLevel, safeLevel),
                        "bestStreak" to maxOf(existingStreak, profile.bestStreak.coerceAtLeast(0)),
                        "badgeIds" to safeBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanPhoto != null) fields["photoUrl"] = cleanPhoto
                    if (cleanCountry != null) fields["countryCode"] = cleanCountry
                    tx.update(allTimeRef, fields)
                } else {
                    val fields = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "periodId" to LeaderboardPeriods.ALL_TIME_ID,
                        "displayName" to cleanName,
                        "score" to profile.totalScore.coerceAtLeast(0),
                        "xp" to profile.xp.coerceAtLeast(0),
                        "level" to safeLevel,
                        "completedRounds" to profile.completedRounds.coerceAtLeast(0),
                        "bestStreak" to profile.bestStreak.coerceAtLeast(0),
                        "badgeIds" to safeBadges,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanPhoto != null) fields["photoUrl"] = cleanPhoto
                    if (cleanCountry != null) fields["countryCode"] = cleanCountry
                    tx.set(allTimeRef, fields)
                }

                listOf(weekSnap to weekRef, monthSnap to monthRef).forEach { (snap, ref) ->
                    if (snap.exists()) {
                        val existingLevel = (snap.get("level") as? Number)?.toInt() ?: 1
                        val existingStreak = (snap.get("bestStreak") as? Number)?.toInt() ?: 0
                        val fields = mutableMapOf<String, Any>(
                            "displayName" to cleanName,
                            "level" to maxOf(existingLevel, safeLevel),
                            "bestStreak" to maxOf(existingStreak, profile.bestStreak.coerceAtLeast(0)),
                            "badgeIds" to safeBadges,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanPhoto != null) fields["photoUrl"] = cleanPhoto
                        if (cleanCountry != null) fields["countryCode"] = cleanCountry
                        tx.update(ref, fields)
                    }
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, allTimeRef.path, auth)
            Result.failure(e)
        }
    }

    override fun observeLeaderboard(
        period: LeaderboardPeriod,
        currentUid: String?
    ): Flow<LeaderboardSnapshot> = flow {
        val signedUid = auth.currentUser?.uid
        if (signedUid.isNullOrBlank() || !isCurrentUserEmailVerified()) {
            throw IllegalStateException("Verified Google or Email sign-in required to view the global leaderboard.")
        }
        val activeUid = currentUid?.takeIf { it == signedUid } ?: signedUid
        val periodId = LeaderboardPeriods.periodIdFor(period)
        val entriesCollection = db.collection("leaderboard_periods")
            .document(periodId)
            .collection("entries")
        val path = entriesCollection.path

        val topQuery = entriesCollection
            .orderBy("score", Query.Direction.DESCENDING)
            .limit(TOP_LEADERBOARD_LIMIT)

        val topFlow = topQuery.snapshots()
        val selfFlow = entriesCollection.document(activeUid).snapshots()

        emitAll(
            combine(topFlow, selfFlow) { topSnap, selfSnap ->
                val entries = topSnap.documents.mapNotNull { doc ->
                    doc.toObject(FirestoreLeaderboardEntry::class.java)
                }
                val topRows = entries.mapIndexed { idx, item ->
                    val uid = item.userId.ifBlank { item.id }
                    item.toPlayerRow(
                        rank = idx + 1,
                        isCurrentUser = uid == activeUid
                    )
                }

                val inTopIndex = topRows.indexOfFirst { it.userId == activeUid }
                val selfEntry = if (selfSnap.exists()) {
                    selfSnap.toObject(FirestoreLeaderboardEntry::class.java)
                } else {
                    null
                }

                val exactRank: Int? = when {
                    inTopIndex >= 0 -> inTopIndex + 1
                    selfEntry != null -> {
                        val higherCount = runCatching {
                            entriesCollection
                                .whereGreaterThan("score", selfEntry.score)
                                .count()
                                .get(AggregateSource.SERVER)
                                .await()
                                .count
                        }.getOrElse {
                            topRows.size.toLong()
                        }
                        (higherCount + 1L).toInt().coerceAtLeast(topRows.size + 1)
                    }
                    else -> null
                }

                val selfRow = when {
                    inTopIndex >= 0 -> topRows[inTopIndex]
                    selfEntry != null && exactRank != null -> selfEntry.toPlayerRow(
                        rank = exactRank,
                        isCurrentUser = true
                    )
                    else -> null
                }

                LeaderboardSnapshot(
                    period = period,
                    periodId = periodId,
                    topPlayers = topRows,
                    currentUserRow = selfRow,
                    currentUserExactRank = exactRank,
                    totalParticipants = maxOf(topRows.size, exactRank ?: 0)
                )
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == signedUid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                }
                throw error
            }
        )
    }

    override suspend fun resetRemoteProgress(uid: String, cleanProfile: PlayerProfileEntity): Result<Unit> {
        var lastPath = "users/$uid"
        return try {
            requireSignedInAs(uid)
            val userRef = db.collection("users").document(uid)

            val activeRef = userRef.collection("active_round").document(ACTIVE_ROUND_DOC_ID)
            lastPath = activeRef.path
            activeRef.delete().await()

            val historyDocs = userRef.collection("question_history").get().await().documents
            for (doc in historyDocs) {
                lastPath = doc.reference.path
                doc.reference.delete().await()
            }

            val roundDocs = userRef.collection("round_history").get().await().documents
            for (doc in roundDocs) {
                lastPath = doc.reference.path
                doc.reference.delete().await()
            }

            pushProfile(uid, cleanProfile).getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, lastPath, auth)
            Result.failure(e)
        }
    }

    private fun leaderboardEntryRef(periodId: String, uid: String) =
        db.collection("leaderboard_periods").document(periodId)
            .collection("entries").document(uid)

    private fun writePeriodUpdate(
        tx: com.google.firebase.firestore.Transaction,
        entryRef: com.google.firebase.firestore.DocumentReference,
        existingSnap: DocumentSnapshot,
        periodId: String,
        uid: String,
        displayName: String,
        photoUrl: String?,
        countryCode: String? = null,
        scoreDelta: Int,
        xpDelta: Int,
        fallbackInitialScore: Int,
        fallbackInitialXp: Int,
        fallbackInitialRounds: Int,
        targetLevel: Int,
        bestStreak: Int,
        badgeIds: List<String>
    ) {
        if (existingSnap.exists()) {
            val prevScore = ((existingSnap.get("score") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val prevXp = ((existingSnap.get("xp") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val prevLevel = ((existingSnap.get("level") as? Number)?.toInt() ?: 1).coerceAtLeast(1)
            val prevRounds = ((existingSnap.get("completedRounds") as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val prevBestStreak = ((existingSnap.get("bestStreak") as? Number)?.toInt() ?: 0).coerceAtLeast(0)

            val nextXp = maxOf(prevXp + xpDelta, prevXp)
            val nextLevel = maxOf(prevLevel, maxOf(targetLevel, AchievementEvaluator.playerLevelForXp(nextXp.toInt())))
            val fields = mutableMapOf<String, Any>(
                "displayName" to displayName,
                "score" to (prevScore + scoreDelta),
                "xp" to nextXp,
                "level" to nextLevel,
                "completedRounds" to (prevRounds + 1),
                "bestStreak" to maxOf(prevBestStreak, bestStreak),
                "badgeIds" to badgeIds,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoUrl != null) fields["photoUrl"] = photoUrl
            if (countryCode != null) fields["countryCode"] = countryCode
            tx.update(entryRef, fields)
        } else {
            val fields = mutableMapOf<String, Any>(
                "userId" to uid,
                "periodId" to periodId,
                "displayName" to displayName,
                "score" to fallbackInitialScore.coerceAtLeast(0),
                "xp" to fallbackInitialXp.coerceAtLeast(0),
                "level" to targetLevel.coerceIn(1, 500),
                "completedRounds" to fallbackInitialRounds.coerceAtLeast(1),
                "bestStreak" to bestStreak.coerceAtLeast(0),
                "badgeIds" to badgeIds,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoUrl != null) fields["photoUrl"] = photoUrl
            if (countryCode != null) fields["countryCode"] = countryCode
            tx.set(entryRef, fields)
        }
    }

    private fun FirestoreLeaderboardEntry.toPlayerRow(
        rank: Int,
        isCurrentUser: Boolean
    ): LeaderboardPlayerRow = LeaderboardPlayerRow(
        userId = userId.ifBlank { id },
        rank = rank,
        displayName = displayName.ifBlank { "Challenger" },
        photoUrl = photoUrl?.takeIf { it.startsWith("https://") },
        score = score.coerceAtLeast(0L).toInt(),
        xp = xp.coerceAtLeast(0L).toInt(),
        level = level.coerceIn(1L, 500L).toInt(),
        completedRounds = completedRounds.coerceAtLeast(0L).toInt(),
        bestStreak = bestStreak.coerceAtLeast(0L).toInt(),
        badgeIds = badgeIds,
        isCurrentUser = isCurrentUser,
        countryCode = CountryCatalog.normalizeCode(countryCode)
    )

    private fun parseProfile(uid: String, snap: DocumentSnapshot): PlayerProfileEntity? {
        if (!snap.exists()) return null
        val displayName = snap.getString("displayName")?.takeIf { it.isNotBlank() } ?: return null
        val updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        val xp = (snap.get("xp") as? Number)?.toInt() ?: 0
        val storedLevel = (snap.get("level") as? Number)?.toInt() ?: 1
        val bestGlobalRank = (snap.get("bestGlobalRank") as? Number)?.toInt() ?: 0
        val badgeList = (snap.get("unlockedBadgeIds") as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }
            ?.distinct()
            ?.take(20)
            .orEmpty()
        return PlayerProfileEntity(
            playerId = uid,
            displayName = displayName,
            email = snap.getString("email"),
            photoUrl = snap.getString("photoUrl")?.takeIf { it.startsWith("https://") },
            isGuest = false,
            isGoogleAccount = true,
            highestRoundScore = (snap.get("highestRoundScore") as? Number)?.toInt() ?: 0,
            totalScore = (snap.get("totalScore") as? Number)?.toInt() ?: 0,
            xp = xp,
            level = maxOf(storedLevel, AchievementEvaluator.playerLevelForXp(xp)),
            bestGlobalRank = bestGlobalRank.coerceAtLeast(0),
            unlockedBadgeIdsCsv = badgeList.joinToString(","),
            completedRounds = (snap.get("completedRounds") as? Number)?.toInt() ?: 0,
            currentRoundNumber = ((snap.get("currentRoundNumber") as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            totalCorrect = (snap.get("totalCorrect") as? Number)?.toInt() ?: 0,
            totalWrong = (snap.get("totalWrong") as? Number)?.toInt() ?: 0,
            bestStreak = (snap.get("bestStreak") as? Number)?.toInt() ?: 0,
            lastPlayedAt = updatedAt,
            countryCode = CountryCatalog.normalizeCode(snap.getString("countryCode")),
            coverId = snap.getString("coverId")?.takeIf { ProfileCoverCatalog.isValidId(it) },
            profileSetupCompleted = snap.getBoolean("profileSetupCompleted") ?: false
        )
    }

    private fun parseActiveRound(uid: String, snap: DocumentSnapshot): ActiveRoundEntity? {
        if (!snap.exists()) return null
        val qIds = parseIntList(snap.get("questionIds"))
        if (qIds.isEmpty()) return null
        val updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        return ActiveRoundEntity(
            playerId = uid,
            submissionId = snap.getString("submissionId").orEmpty(),
            roundNumber = ((snap.get("roundNumber") as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            questionIdsCsv = qIds.joinToString(","),
            currentIndex = (snap.get("currentIndex") as? Number)?.toInt() ?: 0,
            correctCount = (snap.get("correctCount") as? Number)?.toInt() ?: 0,
            wrongCount = (snap.get("wrongCount") as? Number)?.toInt() ?: 0,
            roundScore = (snap.get("roundScore") as? Number)?.toInt() ?: 0,
            currentStreak = (snap.get("currentStreak") as? Number)?.toInt() ?: 0,
            maxRoundStreak = (snap.get("maxRoundStreak") as? Number)?.toInt() ?: 0,
            startedAtMs = (snap.get("startedAtMs") as? Number)?.toLong() ?: updatedAt,
            updatedAt = updatedAt
        )
    }

    private fun parseRoundHistory(uid: String, snap: DocumentSnapshot): RoundHistoryEntity? {
        val roundNumber = (snap.get("roundNumber") as? Number)?.toInt() ?: return null
        val completedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.toDate()?.time ?: System.currentTimeMillis()
        return RoundHistoryEntity(
            playerId = uid,
            roundNumber = roundNumber,
            score = (snap.get("score") as? Number)?.toInt() ?: 0,
            xpEarned = (snap.get("xpEarned") as? Number)?.toInt() ?: 0,
            durationMs = (snap.get("durationMs") as? Number)?.toLong() ?: 0L,
            submissionId = snap.getString("submissionId").orEmpty(),
            correctCount = (snap.get("correctCount") as? Number)?.toInt() ?: 0,
            wrongCount = (snap.get("wrongCount") as? Number)?.toInt() ?: 0,
            maxStreak = (snap.get("maxStreak") as? Number)?.toInt() ?: 0,
            difficultyLevel = ((snap.get("difficultyLevel") as? Number)?.toInt() ?: 1).coerceAtLeast(1),
            completedAt = completedAt
        )
    }

    private fun parseIntList(raw: Any?): List<Int> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { (it as? Number)?.toInt() }
    }

    private fun sanitizeDisplayName(raw: String): String =
        raw.trim().ifBlank { "Challenger" }.take(80)

    private fun sanitizePhotoUrl(raw: String?): String? =
        raw?.trim()?.takeIf { it.startsWith("https://") && it.length <= 512 }

    private fun sanitizeId(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotBlank() && it.length <= 128 && it.matches(VALID_ID_REGEX) }

    companion object {
        private const val BUCKET_SIZE = 500
        private const val ACTIVE_ROUND_DOC_ID = "current"
        private const val COIN_WALLET_DOC_ID = "current"
        private const val LOGIN_STREAK_DOC_ID = "current"
        private const val SHOP_INVENTORY_DOC_ID = "current"
        private const val STATISTICS_DOC_ID = "current"
        private const val DAILY_CHALLENGE_COIN_REWARD = 5L
        private const val NORMAL_ROUND_COIN_REWARD = 2L
        private const val MAX_ROUND_NUMBER = 999_999
        private const val MAX_ROUND_SCORE_DELTA = 15_000L
        private const val MAX_ROUND_XP_DELTA = 3_000L
        private const val TOP_LEADERBOARD_LIMIT = 100L
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
        private val ISO_DATE_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    }
}
