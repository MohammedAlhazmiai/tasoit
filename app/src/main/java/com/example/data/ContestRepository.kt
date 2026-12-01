package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ContestRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("يجب تسجيل الدخول أولاً.")
  }

  private fun requireUserName(): String {
    val user = auth.currentUser
    return user?.displayName?.take(80)?.ifBlank { null }
      ?: user?.phoneNumber?.take(80)?.ifBlank { null }
      ?: "مشرف القناة"
  }

  private fun <T> Flow<T>.logFirestoreErrors(opType: OperationType, path: String, expectedUid: String): Flow<T> =
    this.catch { error ->
      val firestoreError =
        generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val exceptionToLog = firestoreError ?: (error as? Exception)
      if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
        handleFirestoreError(exceptionToLog, opType, path)
      }
      throw error
    }

  fun observeOwnerProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    val path = "users/$userId"
    emitAll(
      db.collection("users")
        .document(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .logFirestoreErrors(OperationType.GET, path, uid)
    )
  }

  suspend fun saveOwnerProfile(
    ownerPhone: String,
    channelName: String,
    channelUrl: String,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val displayName = requireUserName()
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path
      val existing = docRef.get().await()
      val cleanPhone = ownerPhone.trim().take(25)
      val cleanChannel = channelName.trim().take(100)
      val cleanUrl = channelUrl.trim().take(300)

      if (existing.exists()) {
        docRef
          .update(
            mapOf(
              "displayName" to displayName,
              "ownerPhone" to cleanPhone,
              "channelName" to cleanChannel,
              "channelUrl" to cleanUrl,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        docRef
          .set(
            mapOf(
              "userId" to uid,
              "displayName" to displayName,
              "ownerPhone" to cleanPhone,
              "channelName" to cleanChannel,
              "channelUrl" to cleanUrl,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeOwnedContests(ownerId: String): Flow<List<Contest>> = flow {
    val uid = requireUserId()
    val path = "contests"
    emitAll(
      db.collection(path)
        .whereEqualTo("ownerId", ownerId)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(Contest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .logFirestoreErrors(OperationType.LIST, path, uid)
    )
  }

  fun observeActiveContests(): Flow<List<Contest>> = flow {
    val uid = requireUserId()
    val path = "contests"
    emitAll(
      db.collection(path)
        .whereEqualTo("status", ContestStatus.ACTIVE.name)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(Contest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .logFirestoreErrors(OperationType.LIST, path, uid)
    )
  }

  fun observeContestants(contestId: String, asOwner: Boolean, uid: String): Flow<List<Contestant>> = flow {
    val authUid = requireUserId()
    val path = "contests/$contestId/contestants"
    val query =
      if (asOwner) {
        db.collection("contests").document(contestId).collection("contestants").whereEqualTo("ownerId", uid)
      } else {
        db.collection("contests").document(contestId).collection("contestants").whereEqualTo("visible", true)
      }
    emitAll(
      query
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(Contestant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.number }
        }
        .logFirestoreErrors(OperationType.LIST, path, authUid)
    )
  }

  fun observeVotes(contestId: String, asOwner: Boolean, uid: String): Flow<List<ContestVote>> = flow {
    val authUid = requireUserId()
    val path = "contests/$contestId/votes"
    val query =
      if (asOwner) {
        db.collection("contests").document(contestId).collection("votes").whereEqualTo("ownerId", uid)
      } else {
        db.collection("contests").document(contestId).collection("votes").whereEqualTo("status", VoteStatus.APPROVED.name)
      }
    emitAll(
      query
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(ContestVote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .logFirestoreErrors(OperationType.LIST, path, authUid)
    )
  }

  fun observeMyVote(contestId: String, uid: String): Flow<ContestVote?> = flow {
    val authUid = requireUserId()
    val path = "contests/$contestId/votes/$uid"
    emitAll(
      db.collection("contests")
        .document(contestId)
        .collection("votes")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(ContestVote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .logFirestoreErrors(OperationType.GET, path, authUid)
    )
  }

  suspend fun createContest(
    channelName: String,
    channelUrl: String,
    title: String,
    announcement: String,
    defaultPostFormat: PostFormat,
    requireChannelFollow: Boolean,
    maxVotesPerMinute: Int,
    startingNumber: Int,
  ): Result<String> {
    var docPath = "contests"
    return try {
      val uid = requireUserId()
      val cleanChannel = channelName.trim().take(100)
      val cleanTitle = title.trim().take(120)
      require(cleanChannel.isNotEmpty()) { "يرجى إدخال اسم القناة" }
      require(cleanTitle.isNotEmpty()) { "يرجى إدخال عنوان المسابقة" }

      val docRef = db.collection("contests").document()
      docPath = docRef.path
      docRef
        .set(
          mapOf(
            "ownerId" to uid,
            "channelName" to cleanChannel,
            "channelUrl" to channelUrl.trim().take(300),
            "title" to cleanTitle,
            "announcement" to announcement.trim().take(500),
            "defaultPostFormat" to defaultPostFormat.name,
            "requireChannelFollow" to requireChannelFollow,
            "maxVotesPerMinute" to maxVotesPerMinute.coerceIn(1, 500),
            "status" to ContestStatus.ACTIVE.name,
            "nextNumber" to startingNumber.coerceIn(1, 100000),
            "winnerContestantName" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateContestSettings(
    contestId: String,
    status: ContestStatus? = null,
    requireChannelFollow: Boolean? = null,
    maxVotesPerMinute: Int? = null,
    winnerContestantName: String? = null,
  ): Result<Unit> {
    val docPath = "contests/$contestId"
    return try {
      requireUserId()
      val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
      if (status != null) updates["status"] = status.name
      if (requireChannelFollow != null) updates["requireChannelFollow"] = requireChannelFollow
      if (maxVotesPerMinute != null) updates["maxVotesPerMinute"] = maxVotesPerMinute.coerceIn(1, 500)
      if (winnerContestantName != null) updates["winnerContestantName"] = winnerContestantName.trim().take(100)
      db.collection("contests").document(contestId).update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun addContestant(
    contest: Contest,
    name: String,
    customNumber: Int?,
    postFormat: PostFormat,
  ): Result<Contestant> {
    val docPath = "contests/${contest.id}/contestants"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().take(100)
      require(cleanName.isNotEmpty()) { "يرجى إدخال اسم المتسابق" }
      val assignedNumber = (customNumber ?: contest.nextNumber).coerceIn(1, 100000)

      val contestantRef = db.collection("contests").document(contest.id).collection("contestants").document()
      val contestRef = db.collection("contests").document(contest.id)

      val batch = db.batch()
      batch.set(
        contestantRef,
        mapOf(
          "ownerId" to uid,
          "contestId" to contest.id,
          "number" to assignedNumber,
          "name" to cleanName,
          "postFormat" to postFormat.name,
          "visible" to true,
          "publishedToChannel" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      val nextNum = maxOf(contest.nextNumber, assignedNumber + 1).coerceAtMost(100000)
      batch.update(
        contestRef,
        mapOf(
          "nextNumber" to nextNum,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()

      Result.success(
        Contestant(
          id = contestantRef.id,
          ownerId = uid,
          contestId = contest.id,
          number = assignedNumber,
          name = cleanName,
          postFormat = postFormat.name,
          visible = true,
          publishedToChannel = false,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun bulkAddContestants(
    contest: Contest,
    names: List<String>,
    postFormat: PostFormat,
  ): Result<Int> {
    val docPath = "contests/${contest.id}/contestants"
    return try {
      val uid = requireUserId()
      val cleanNames = names.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(50)
      require(cleanNames.isNotEmpty()) { "أدخل اسماً واحداً على الأقل" }

      var currentNum = contest.nextNumber.coerceIn(1, 100000)
      val batch = db.batch()
      cleanNames.forEach { cleanName ->
        val ref = db.collection("contests").document(contest.id).collection("contestants").document()
        batch.set(
          ref,
          mapOf(
            "ownerId" to uid,
            "contestId" to contest.id,
            "number" to currentNum,
            "name" to cleanName,
            "postFormat" to postFormat.name,
            "visible" to true,
            "publishedToChannel" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        currentNum = (currentNum + 1).coerceAtMost(100000)
      }
      batch.update(
        db.collection("contests").document(contest.id),
        mapOf(
          "nextNumber" to currentNum,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      Result.success(cleanNames.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun markContestantPublished(contestId: String, contestantId: String, published: Boolean): Result<Unit> {
    val docPath = "contests/$contestId/contestants/$contestantId"
    return try {
      requireUserId()
      db.collection("contests")
        .document(contestId)
        .collection("contestants")
        .document(contestantId)
        .update(
          mapOf(
            "publishedToChannel" to published,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteContestant(contestId: String, contestantId: String): Result<Unit> {
    val docPath = "contests/$contestId/contestants/$contestantId"
    return try {
      requireUserId()
      db.collection("contests")
        .document(contestId)
        .collection("contestants")
        .document(contestantId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun castVote(
    contest: Contest,
    contestant: Contestant,
    emoji: String,
    followedChannel: Boolean,
    recentApprovedVotesLastMinute: Int,
  ): Result<VoteStatus> {
    val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً"))
    val docPath = "contests/${contest.id}/votes/$uid"
    return try {
      if (contest.requireChannelFollow && !followedChannel) {
        return Result.failure(IllegalStateException("يجب متابعة قناة واتساب أولاً لكي يُحتسب تصويتك."))
      }

      val isBurstSuspected = recentApprovedVotesLastMinute >= contest.maxVotesPerMinute
      val voteStatus = if (isBurstSuspected) VoteStatus.FLAGGED else VoteStatus.APPROVED
      val flagReason =
        if (isBurstSuspected) {
          "تجاوز حد السرعة (${contest.maxVotesPerMinute} صوت/دقيقة) — قيد مراجعة المشرف"
        } else {
          ""
        }

      db.collection("contests")
        .document(contest.id)
        .collection("votes")
        .document(uid)
        .set(
          mapOf(
            "voterUid" to uid,
            "voterName" to requireUserName(),
            "ownerId" to contest.ownerId,
            "contestId" to contest.id,
            "contestantId" to contestant.id,
            "contestantNumber" to contestant.number,
            "emoji" to emoji.take(12),
            "followedChannel" to followedChannel,
            "status" to voteStatus.name,
            "flagReason" to flagReason,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(voteStatus)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun moderateVote(
    contestId: String,
    voteId: String,
    newStatus: VoteStatus,
    reason: String,
  ): Result<Unit> {
    val docPath = "contests/$contestId/votes/$voteId"
    return try {
      requireUserId()
      db.collection("contests")
        .document(contestId)
        .collection("votes")
        .document(voteId)
        .update(
          mapOf(
            "status" to newStatus.name,
            "flagReason" to reason.trim().take(160),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteVote(contestId: String, voteId: String): Result<Unit> {
    val docPath = "contests/$contestId/votes/$voteId"
    return try {
      requireUserId()
      db.collection("contests")
        .document(contestId)
        .collection("votes")
        .document(voteId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteAllFlaggedVotes(contestId: String, flaggedVoteIds: List<String>): Result<Int> {
    val docPath = "contests/$contestId/votes"
    return try {
      requireUserId()
      val batch = db.batch()
      flaggedVoteIds.take(200).forEach { voteId ->
        val ref = db.collection("contests").document(contestId).collection("votes").document(voteId)
        batch.delete(ref)
      }
      batch.commit().await()
      Result.success(flaggedVoteIds.take(200).size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  fun observeViolationAlerts(contestId: String, ownerUid: String): Flow<List<ViolationAlert>> = flow {
    val authUid = requireUserId()
    val path = "contests/$contestId/alerts"
    emitAll(
      db.collection("contests")
        .document(contestId)
        .collection("alerts")
        .whereEqualTo("ownerId", ownerUid)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(ViolationAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .logFirestoreErrors(OperationType.LIST, path, authUid)
    )
  }

  suspend fun recordViolationAlertAndPurgeVotes(
    contestId: String,
    contestantId: String,
    contestantNumber: Int,
    contestantName: String,
    voteIdsToDelete: List<String>,
    attackType: String,
    aiSummary: String,
  ): Result<Int> {
    val docPath = "contests/$contestId/alerts"
    return try {
      val uid = requireUserId()
      val uniqueIds = voteIdsToDelete.distinct().take(200)
      val contestRef = db.collection("contests").document(contestId)
      val alertRef = contestRef.collection("alerts").document()
      val batch = db.batch()

      uniqueIds.forEach { voteId ->
        batch.delete(contestRef.collection("votes").document(voteId))
      }
      batch.set(
        alertRef,
        mapOf(
          "ownerId" to uid,
          "contestId" to contestId,
          "contestantId" to contestantId,
          "contestantNumber" to contestantNumber.coerceIn(1, 100000),
          "contestantName" to contestantName.trim().take(100).ifBlank { "متسابق" },
          "removedVotesCount" to uniqueIds.size,
          "attackType" to attackType.trim().take(120).ifBlank { "رشق وهمي" },
          "aiSummary" to aiSummary.trim().take(500).ifBlank { "تم حذف الأصوات الوهمية تلقائياً." },
          "decision" to AlertDecision.PENDING.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      Result.success(uniqueIds.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun decideOnViolationAlert(
    contestId: String,
    alertId: String,
    contestantId: String,
    removeContestant: Boolean,
    remainingVoteIdsForContestant: List<String>,
  ): Result<Unit> {
    val docPath = "contests/$contestId/alerts/$alertId"
    return try {
      requireUserId()
      val contestRef = db.collection("contests").document(contestId)
      val alertRef = contestRef.collection("alerts").document(alertId)
      val batch = db.batch()
      if (removeContestant) {
        batch.update(
          alertRef,
          mapOf(
            "decision" to AlertDecision.REMOVED.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.delete(contestRef.collection("contestants").document(contestantId))
        remainingVoteIdsForContestant.distinct().take(200).forEach { voteId ->
          batch.delete(contestRef.collection("votes").document(voteId))
        }
      } else {
        batch.update(
          alertRef,
          mapOf(
            "decision" to AlertDecision.KEPT.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }
}
