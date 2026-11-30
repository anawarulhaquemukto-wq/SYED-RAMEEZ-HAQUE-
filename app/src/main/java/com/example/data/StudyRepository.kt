package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.SpacedRepetitionEngine
import com.example.core.StreakDateUtils
import com.example.core.handleFirestoreError
import com.example.model.Flashcard
import com.example.model.FlashcardDeck
import com.example.model.GeneratedFlashcardDraft
import com.example.model.GroupMessage
import com.example.model.GroupQuizChallenge
import com.example.model.GroupQuizResponse
import com.example.model.QuizBankQuestion
import com.example.model.QuizQuestion
import com.example.model.QuizResult
import com.example.model.ReviewSchedule
import com.example.model.SharedFlashcard
import com.example.model.StudyMode
import com.example.model.StudySession
import com.example.model.SubjectStreak
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class StudyRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

  private fun <T> Flow<T>.logFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
    catch { error ->
      val firestoreError =
        generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val exceptionToLog = firestoreError ?: (error as? Exception)
      if (exceptionToLog != null && auth.currentUser?.uid == uid) {
        handleFirestoreError(exceptionToLog, op, path)
      }
      throw error
    }

  // --- USER PROFILE ---

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "Refusing cross-user profile observation." }
    val path = "users/$userId"
    emitAll(
      db.collection("users")
        .document(userId)
        .snapshots()
        .map { snap ->
          if (snap.exists()) {
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .logFirestoreErrors(uid, OperationType.GET, path)
    )
  }

  suspend fun saveUserProfile(
    userId: String,
    displayName: String,
    gradeLevel: String,
    subjects: List<String>,
    preferredStudyMode: StudyMode,
    dailyGoalMinutes: Long,
    isNewProfile: Boolean,
  ): Result<Unit> {
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Refusing cross-user profile write." }
      val cleanName = displayName.trim().ifBlank { "Student" }.take(60)
      val cleanGrade = gradeLevel.trim().ifBlank { "Class 10" }.take(40)
      val cleanSubjects =
        subjects.map { it.trim().take(40) }.filter { it.isNotBlank() }.distinct().take(12).ifEmpty {
          listOf("General Studies")
        }
      val cleanGoal = dailyGoalMinutes.coerceIn(5L, 360L)
      val docRef = db.collection("users").document(userId)

      if (isNewProfile) {
        val today = StreakDateUtils.currentLocalEpochDay()
        val payload =
          mapOf(
            "userId" to uid,
            "displayName" to cleanName,
            "gradeLevel" to cleanGrade,
            "subjects" to cleanSubjects,
            "preferredStudyMode" to preferredStudyMode.key,
            "dailyGoalMinutes" to cleanGoal,
            "totalCardsReviewed" to 0L,
            "totalQuizzesCompleted" to 0L,
            "totalStudyMinutes" to 0L,
            "streakDays" to 1L,
            "longestStreakDays" to 1L,
            "lastStudyEpochDay" to today,
            "todayStudyMinutes" to 0L,
            "recentStudyEpochDays" to listOf(today),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.set(payload).await()
      } else {
        docRef
          .update(
            mapOf(
              "displayName" to cleanName,
              "gradeLevel" to cleanGrade,
              "subjects" to cleanSubjects,
              "preferredStudyMode" to preferredStudyMode.key,
              "dailyGoalMinutes" to cleanGoal,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, if (isNewProfile) OperationType.CREATE else OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updatePreferredStudyMode(userId: String, mode: StudyMode): Result<Unit> {
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.collection("users")
        .document(userId)
        .update(
          mapOf(
            "preferredStudyMode" to mode.key,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  private fun buildUserStreakUpdateMap(
    userSnap: DocumentSnapshot?,
    addedMinutes: Long,
  ): Map<String, Any> {
    val today = StreakDateUtils.currentLocalEpochDay()
    val prevStreak = userSnap?.getLong("streakDays") ?: 0L
    val prevLongest = userSnap?.getLong("longestStreakDays") ?: prevStreak
    val prevLastDay = userSnap?.getLong("lastStudyEpochDay") ?: 0L
    val prevTodayMinutes = userSnap?.getLong("todayStudyMinutes") ?: 0L
    val prevRecentDays =
      (userSnap?.get("recentStudyEpochDays") as? List<*>)
        ?.mapNotNull { (it as? Number)?.toLong() }
        .orEmpty()

    val computed =
      StreakDateUtils.computeNextStreakMetrics(
        prevStreakDays = prevStreak,
        prevLongestStreakDays = prevLongest,
        prevLastStudyEpochDay = prevLastDay,
        prevTodayMinutes = prevTodayMinutes,
        prevRecentDays = prevRecentDays,
        addedMinutes = addedMinutes,
        todayEpochDay = today,
      )

    return mapOf(
      "streakDays" to computed.streakDays,
      "longestStreakDays" to computed.longestStreakDays,
      "lastStudyEpochDay" to computed.lastStudyEpochDay,
      "todayStudyMinutes" to computed.todayStudyMinutes,
      "recentStudyEpochDays" to computed.recentStudyEpochDays,
    )
  }

  private fun buildSubjectStreakWrite(
    uid: String,
    subject: String,
    subjectSnap: DocumentSnapshot?,
    addedMinutes: Long,
  ): Pair<Map<String, Any>, Boolean> {
    val today = StreakDateUtils.currentLocalEpochDay()
    val exists = subjectSnap != null && subjectSnap.exists()
    val prevStreak = subjectSnap?.getLong("streakDays") ?: 0L
    val prevLongest = subjectSnap?.getLong("longestStreakDays") ?: prevStreak
    val prevLastDay = subjectSnap?.getLong("lastStudyEpochDay") ?: 0L
    val prevTodayMinutes = subjectSnap?.getLong("todayStudyMinutes") ?: 0L
    val prevTotalMinutes = subjectSnap?.getLong("totalStudyMinutes") ?: 0L
    val prevRecentDays =
      (subjectSnap?.get("recentStudyEpochDays") as? List<*>)
        ?.mapNotNull { (it as? Number)?.toLong() }
        .orEmpty()

    val computed =
      StreakDateUtils.computeNextStreakMetrics(
        prevStreakDays = prevStreak,
        prevLongestStreakDays = prevLongest,
        prevLastStudyEpochDay = prevLastDay,
        prevTodayMinutes = prevTodayMinutes,
        prevRecentDays = prevRecentDays,
        addedMinutes = addedMinutes,
        todayEpochDay = today,
      )
    val cleanSubject = subject.trim().take(40)
    val nextTotalMinutes = (prevTotalMinutes.coerceAtLeast(0L) + addedMinutes.coerceAtLeast(0L))

    return if (!exists) {
      mapOf(
        "userId" to uid,
        "subject" to cleanSubject,
        "streakDays" to computed.streakDays,
        "longestStreakDays" to computed.longestStreakDays,
        "lastStudyEpochDay" to computed.lastStudyEpochDay,
        "todayStudyMinutes" to computed.todayStudyMinutes,
        "totalStudyMinutes" to nextTotalMinutes,
        "recentStudyEpochDays" to computed.recentStudyEpochDays,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ) to true
    } else {
      mapOf(
        "subject" to cleanSubject,
        "streakDays" to computed.streakDays,
        "longestStreakDays" to computed.longestStreakDays,
        "lastStudyEpochDay" to computed.lastStudyEpochDay,
        "todayStudyMinutes" to computed.todayStudyMinutes,
        "totalStudyMinutes" to nextTotalMinutes,
        "recentStudyEpochDays" to computed.recentStudyEpochDays,
        "updatedAt" to FieldValue.serverTimestamp(),
      ) to false
    }
  }

  fun observeSubjectStreaks(userId: String): Flow<List<SubjectStreak>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/subjectStreaks"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("subjectStreaks")
        .snapshots()
        .map { snap ->
          snap.toObjects(SubjectStreak::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun recordDailyStudyPulse(
    userId: String,
    addedMinutes: Long = 5L,
    subject: String? = null,
  ): Result<Unit> {
    val userRef = db.collection("users").document(userId)
    val concreteSubject = subject?.trim()?.take(40)?.takeIf { StreakDateUtils.isConcreteSubject(it) }
    val subjectRef =
      concreteSubject?.let {
        userRef.collection("subjectStreaks").document(StreakDateUtils.subjectDocKey(it))
      }
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safeAdded = addedMinutes.coerceIn(1L, 120L)
      db.runTransaction { tx ->
        val snap = tx.get(userRef)
        val subjectSnap = subjectRef?.let { tx.get(it) }
        if (snap.exists()) {
          val updates =
            buildUserStreakUpdateMap(snap, safeAdded) +
              mapOf(
                "totalStudyMinutes" to FieldValue.increment(safeAdded),
                "updatedAt" to FieldValue.serverTimestamp(),
              )
          tx.update(userRef, updates)
        }
        if (concreteSubject != null && subjectRef != null) {
          val (payload, isCreate) =
            buildSubjectStreakWrite(uid, concreteSubject, subjectSnap, safeAdded)
          if (isCreate) tx.set(subjectRef, payload) else tx.update(subjectRef, payload)
        }
        null
      }.await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, subjectRef?.path ?: userRef.path)
      Result.failure(e)
    }
  }

  // --- FLASHCARD DECKS & CARDS ---

  fun observeDecks(userId: String): Flow<List<FlashcardDeck>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/decks"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("decks")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(FlashcardDeck::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  fun observeDeckCards(userId: String, deckId: String): Flow<List<Flashcard>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    require(deckId.isNotBlank())
    val path = "users/$userId/decks/$deckId/cards"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("decks")
        .document(deckId)
        .collection("cards")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(Flashcard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.nextReviewAtMillis }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  fun observeReviewSchedules(userId: String): Flow<List<ReviewSchedule>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/reviewSchedules"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("reviewSchedules")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(ReviewSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.nextReviewAtMillis }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun createDeckWithCards(
    userId: String,
    title: String,
    subject: String,
    description: String,
    initialCards: List<GeneratedFlashcardDraft>,
  ): Result<String> {
    val deckRef = db.collection("users").document(userId).collection("decks").document()
    val path = deckRef.path
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanTitle = title.trim().take(80)
      require(cleanTitle.isNotBlank()) { "Deck title is required." }
      val cleanSubject = subject.trim().ifBlank { "General" }.take(40)
      val cleanDesc = description.trim().take(240)
      val cleanCards =
        initialCards.filter { it.front.isNotBlank() && it.back.isNotBlank() }.take(50)

      val batch = db.batch()
      batch.set(
        deckRef,
        mapOf(
          "userId" to uid,
          "title" to cleanTitle,
          "subject" to cleanSubject,
          "description" to cleanDesc,
          "cardCount" to cleanCards.size.toLong(),
          "masteredCount" to 0L,
          "lastAccuracyPercent" to 0L,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )

      val now = System.currentTimeMillis()
      val schedulesCol = db.collection("users").document(uid).collection("reviewSchedules")
      for (draft in cleanCards) {
        val cardRef = deckRef.collection("cards").document()
        batch.set(
          cardRef,
          mapOf(
            "userId" to uid,
            "deckId" to deckRef.id,
            "front" to draft.front.trim().take(400),
            "back" to draft.back.trim().take(800),
            "hint" to draft.hint.trim().take(200),
            "masteryLevel" to 0L,
            "reviewCount" to 0L,
            "correctCount" to 0L,
            "nextReviewAtMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
        batch.set(
          schedulesCol.document(cardRef.id),
          mapOf(
            "userId" to uid,
            "deckId" to deckRef.id,
            "cardId" to cardRef.id,
            "subject" to cleanSubject,
            "deckTitle" to cleanTitle,
            "easeFactor" to 2.5,
            "intervalDays" to 0L,
            "intervalMinutes" to 1L,
            "repetitions" to 0L,
            "lapses" to 0L,
            "lastQuality" to 2L,
            "averagePerformance" to 0.0,
            "totalReviews" to 0L,
            "lastReviewedAtMillis" to 0L,
            "nextReviewAtMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(deckRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun addCardToDeck(
    userId: String,
    deckId: String,
    front: String,
    back: String,
    hint: String,
  ): Result<Unit> {
    val deckRef = db.collection("users").document(userId).collection("decks").document(deckId)
    val cardRef = deckRef.collection("cards").document()
    val scheduleRef = db.collection("users").document(userId).collection("reviewSchedules").document(cardRef.id)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanFront = front.trim().take(400)
      val cleanBack = back.trim().take(800)
      require(cleanFront.isNotBlank() && cleanBack.isNotBlank()) { "Front and back are required." }

      val deckSnap = deckRef.get().await()
      val deckSubject =
        deckSnap.getString("subject")?.trim()?.ifBlank { "General" }?.take(40) ?: "General"
      val deckTitle = deckSnap.getString("title")?.trim()?.take(80) ?: ""
      val now = System.currentTimeMillis()

      val batch = db.batch()
      batch.set(
        cardRef,
        mapOf(
          "userId" to uid,
          "deckId" to deckId,
          "front" to cleanFront,
          "back" to cleanBack,
          "hint" to hint.trim().take(200),
          "masteryLevel" to 0L,
          "reviewCount" to 0L,
          "correctCount" to 0L,
          "nextReviewAtMillis" to now,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.set(
        scheduleRef,
        mapOf(
          "userId" to uid,
          "deckId" to deckId,
          "cardId" to cardRef.id,
          "subject" to deckSubject,
          "deckTitle" to deckTitle,
          "easeFactor" to 2.5,
          "intervalDays" to 0L,
          "intervalMinutes" to 1L,
          "repetitions" to 0L,
          "lapses" to 0L,
          "lastQuality" to 2L,
          "averagePerformance" to 0.0,
          "totalReviews" to 0L,
          "lastReviewedAtMillis" to 0L,
          "nextReviewAtMillis" to now,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.update(
        deckRef,
        mapOf(
          "cardCount" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, cardRef.path)
      Result.failure(e)
    }
  }

  /**
   * Grades a flashcard using the SM-2 spaced-repetition algorithm (quality: 0=Again, 1=Hard,
   * 2=Good, 3=Easy) and atomically persists the ReviewSchedule document, card, deck, and streak.
   */
  suspend fun recordCardReview(
    userId: String,
    deck: FlashcardDeck,
    card: Flashcard,
    quality: Int,
    allDeckCards: List<Flashcard>,
  ): Result<Unit> {
    val cardRef =
      db.collection("users")
        .document(userId)
        .collection("decks")
        .document(deck.id)
        .collection("cards")
        .document(card.id)
    val deckRef = db.collection("users").document(userId).collection("decks").document(deck.id)
    val userRef = db.collection("users").document(userId)
    val scheduleRef = userRef.collection("reviewSchedules").document(card.id)
    return try {
      val uid = requireUserId()
      check(uid == userId)

      val scheduleSnap = scheduleRef.get().await()
      val existingSchedule =
        if (scheduleSnap.exists()) {
          scheduleSnap.toObject(ReviewSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else {
          null
        }
      val now = System.currentTimeMillis()
      val sm2 = SpacedRepetitionEngine.computeNextReview(existingSchedule, card, quality, now)
      val cleanSubject = deck.subject.trim().ifBlank { "General" }.take(40)
      val cleanDeckTitle = deck.title.trim().take(80)

      val updatedMasteredCount =
        allDeckCards.count { c ->
          val m = if (c.id == card.id) sm2.masteryLevel else c.masteryLevel
          m >= 4L
        }.toLong()

      val totalCorrect =
        allDeckCards.sumOf { c ->
          if (c.id == card.id) c.correctCount + (if (sm2.isCorrect) 1L else 0L) else c.correctCount
        }
      val totalReviews =
        allDeckCards.sumOf { c -> if (c.id == card.id) c.reviewCount + 1L else c.reviewCount }
      val accuracy =
        if (totalReviews > 0L) ((totalCorrect * 100L) / totalReviews).coerceIn(0L, 100L) else 0L

      val concreteSubject = deck.subject.trim().take(40).takeIf { StreakDateUtils.isConcreteSubject(it) }
      val subjectRef =
        concreteSubject?.let {
          userRef.collection("subjectStreaks").document(StreakDateUtils.subjectDocKey(it))
        }
      val userSnap = userRef.get().await()
      val subjectSnap = subjectRef?.get()?.await()
      val batch = db.batch()
      batch.update(
        cardRef,
        mapOf(
          "masteryLevel" to sm2.masteryLevel,
          "reviewCount" to FieldValue.increment(1L),
          "correctCount" to FieldValue.increment(if (sm2.isCorrect) 1L else 0L),
          "nextReviewAtMillis" to sm2.nextReviewAtMillis,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      if (scheduleSnap.exists()) {
        batch.update(
          scheduleRef,
          mapOf(
            "subject" to cleanSubject,
            "deckTitle" to cleanDeckTitle,
            "easeFactor" to sm2.easeFactor,
            "intervalDays" to sm2.intervalDays,
            "intervalMinutes" to sm2.intervalMinutes,
            "repetitions" to sm2.repetitions,
            "lapses" to sm2.lapses,
            "lastQuality" to sm2.lastQuality,
            "averagePerformance" to sm2.averagePerformance,
            "totalReviews" to sm2.totalReviews,
            "lastReviewedAtMillis" to sm2.lastReviewedAtMillis,
            "nextReviewAtMillis" to sm2.nextReviewAtMillis,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      } else {
        batch.set(
          scheduleRef,
          mapOf(
            "userId" to uid,
            "deckId" to deck.id,
            "cardId" to card.id,
            "subject" to cleanSubject,
            "deckTitle" to cleanDeckTitle,
            "easeFactor" to sm2.easeFactor,
            "intervalDays" to sm2.intervalDays,
            "intervalMinutes" to sm2.intervalMinutes,
            "repetitions" to sm2.repetitions,
            "lapses" to sm2.lapses,
            "lastQuality" to sm2.lastQuality,
            "averagePerformance" to sm2.averagePerformance,
            "totalReviews" to sm2.totalReviews,
            "lastReviewedAtMillis" to sm2.lastReviewedAtMillis,
            "nextReviewAtMillis" to sm2.nextReviewAtMillis,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.update(
        deckRef,
        mapOf(
          "masteredCount" to updatedMasteredCount,
          "lastAccuracyPercent" to accuracy,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      if (userSnap.exists()) {
        batch.update(
          userRef,
          buildUserStreakUpdateMap(userSnap, 1L) +
            mapOf(
              "totalCardsReviewed" to FieldValue.increment(1L),
              "totalStudyMinutes" to FieldValue.increment(1L),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
      }
      if (concreteSubject != null && subjectRef != null) {
        val (payload, isCreate) = buildSubjectStreakWrite(uid, concreteSubject, subjectSnap, 1L)
        if (isCreate) batch.set(subjectRef, payload) else batch.update(subjectRef, payload)
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, scheduleRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> {
    val deckRef = db.collection("users").document(userId).collection("decks").document(deckId)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cards = deckRef.collection("cards").get().await()
      val schedules =
        db.collection("users")
          .document(userId)
          .collection("reviewSchedules")
          .whereEqualTo("deckId", deckId)
          .get()
          .await()
      val refsToDelete =
        cards.documents.map { it.reference } + schedules.documents.map { it.reference } + deckRef
      refsToDelete.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { ref -> batch.delete(ref) }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, deckRef.path)
      Result.failure(e)
    }
  }

  // --- QUIZ RESULTS & PROGRESS TRACKING ---

  fun observeQuizResults(userId: String): Flow<List<QuizResult>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/quizResults"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("quizResults")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(QuizResult::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun recordQuizResult(
    userId: String,
    subject: String,
    topic: String,
    quizTitle: String,
    correctCount: Int,
    totalQuestions: Int,
    durationSeconds: Long,
    weakTopics: List<String>,
    studyMode: String = "quiz",
  ): Result<Unit> {
    val resultRef = db.collection("users").document(userId).collection("quizResults").document()
    val userRef = db.collection("users").document(userId)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safeTotal = totalQuestions.coerceIn(1, 50)
      val safeCorrect = correctCount.coerceIn(0, safeTotal)
      val scorePercent = ((safeCorrect * 100L) / safeTotal).coerceIn(0L, 100L)
      val cleanWeak = weakTopics.map { it.trim().take(60) }.filter { it.isNotBlank() }.distinct().take(10)
      val addedMinutes = (durationSeconds / 60L).coerceAtLeast(1L)

      val cleanSubject = subject.trim().ifBlank { "General" }.take(40)
      val concreteSubject = cleanSubject.takeIf { StreakDateUtils.isConcreteSubject(it) }
      val subjectRef =
        concreteSubject?.let {
          userRef.collection("subjectStreaks").document(StreakDateUtils.subjectDocKey(it))
        }
      val userSnap = userRef.get().await()
      val subjectSnap = subjectRef?.get()?.await()
      val batch = db.batch()
      batch.set(
        resultRef,
        mapOf(
          "userId" to uid,
          "subject" to cleanSubject,
          "topic" to topic.trim().ifBlank { "Mixed Review" }.take(80),
          "quizTitle" to quizTitle.trim().ifBlank { "Practice Quiz" }.take(100),
          "correctCount" to safeCorrect.toLong(),
          "totalQuestions" to safeTotal.toLong(),
          "scorePercent" to scorePercent,
          "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
          "weakTopics" to cleanWeak,
          "studyMode" to studyMode,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      if (userSnap.exists()) {
        batch.update(
          userRef,
          buildUserStreakUpdateMap(userSnap, addedMinutes) +
            mapOf(
              "totalQuizzesCompleted" to FieldValue.increment(1L),
              "totalStudyMinutes" to FieldValue.increment(addedMinutes),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
      }
      if (concreteSubject != null && subjectRef != null) {
        val (payload, isCreate) =
          buildSubjectStreakWrite(uid, concreteSubject, subjectSnap, addedMinutes)
        if (isCreate) batch.set(subjectRef, payload) else batch.update(subjectRef, payload)
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, resultRef.path)
      Result.failure(e)
    }
  }

  // --- ADAPTIVE QUIZ QUESTION BANK ---

  fun observeQuestionBank(userId: String): Flow<List<QuizBankQuestion>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/questionBank"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("questionBank")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(QuizBankQuestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun fetchQuestionBankForSubject(
    userId: String,
    subject: String,
  ): Result<List<QuizBankQuestion>> {
    val path = "users/$userId/questionBank"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val snap =
        db.collection("users")
          .document(userId)
          .collection("questionBank")
          .get()
          .await()
      val items =
        snap
          .toObjects(QuizBankQuestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .filter {
            subject.equals("All", ignoreCase = true) ||
              it.subject.equals(subject.trim(), ignoreCase = true)
          }
      Result.success(items)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path)
      Result.failure(e)
    }
  }

  suspend fun saveQuestionsToBank(
    userId: String,
    subject: String,
    topic: String,
    questions: List<QuizQuestion>,
  ): Result<List<QuizBankQuestion>> {
    val colRef = db.collection("users").document(userId).collection("questionBank")
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanSubject = subject.trim().ifBlank { "General" }.take(40)
      val cleanTopic = topic.trim().ifBlank { "Core Concepts" }.take(80)

      val existingSnap = colRef.get().await()
      val existingTexts =
        existingSnap
          .toObjects(QuizBankQuestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          .map { it.question.trim().lowercase() }
          .toSet()

      val batch = db.batch()
      val saved = mutableListOf<QuizBankQuestion>()

      questions.take(20).forEach { q ->
        val cleanQuestion = q.question.trim().take(600)
        val cleanOptions = q.options.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(4)
        if (cleanQuestion.length >= 3 && cleanOptions.size >= 2 && cleanQuestion.lowercase() !in existingTexts) {
          val docRef = colRef.document()
          val safeCorrect = q.correctIndex.coerceIn(0, cleanOptions.size - 1).toLong()
          val cleanSubtopic = q.subtopic.trim().ifBlank { cleanTopic }.take(80)
          val cleanExplanation =
            q.explanation.trim().ifBlank { "Review $cleanSubtopic in your notes." }.take(800)
          val safeDifficulty = q.difficulty.coerceIn(1, 3).toLong()

          batch.set(
            docRef,
            mapOf(
              "userId" to uid,
              "subject" to cleanSubject,
              "topic" to cleanTopic,
              "subtopic" to cleanSubtopic,
              "question" to cleanQuestion,
              "options" to cleanOptions,
              "correctIndex" to safeCorrect,
              "explanation" to cleanExplanation,
              "difficulty" to safeDifficulty,
              "timesAnswered" to 0L,
              "timesCorrect" to 0L,
              "streak" to 0L,
              "lastAnsweredAtMillis" to 0L,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          )
          saved +=
            QuizBankQuestion(
              id = docRef.id,
              userId = uid,
              subject = cleanSubject,
              topic = cleanTopic,
              subtopic = cleanSubtopic,
              question = cleanQuestion,
              options = cleanOptions,
              correctIndex = safeCorrect,
              explanation = cleanExplanation,
              difficulty = safeDifficulty,
              timesAnswered = 0L,
              timesCorrect = 0L,
              streak = 0L,
              lastAnsweredAtMillis = 0L,
            )
        }
      }

      if (saved.isNotEmpty()) {
        batch.commit().await()
      }
      Result.success(saved)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, colRef.path)
      Result.failure(e)
    }
  }

  suspend fun addCustomQuestionToBank(
    userId: String,
    subject: String,
    topic: String,
    subtopic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ): Result<QuizBankQuestion> {
    val draft =
      QuizQuestion(
        question = question,
        options = options,
        correctIndex = correctIndex,
        explanation = explanation,
        subtopic = subtopic.ifBlank { topic },
        difficulty = difficulty,
      )
    return saveQuestionsToBank(userId, subject, topic, listOf(draft)).mapCatching { list ->
      list.firstOrNull()
        ?: throw IllegalArgumentException("Question was invalid or already exists in your bank.")
    }
  }

  suspend fun recordQuestionAttempt(
    userId: String,
    question: QuizBankQuestion,
    wasCorrect: Boolean,
  ): Result<Unit> {
    if (question.id.isBlank()) return Result.success(Unit)
    val qRef =
      db.collection("users")
        .document(userId)
        .collection("questionBank")
        .document(question.id)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val nextAnswered = question.timesAnswered + 1L
      val nextCorrect = question.timesCorrect + (if (wasCorrect) 1L else 0L)
      val nextStreak = if (wasCorrect) question.streak + 1L else 0L
      qRef
        .update(
          mapOf(
            "timesAnswered" to nextAnswered,
            "timesCorrect" to nextCorrect,
            "streak" to nextStreak,
            "lastAnsweredAtMillis" to System.currentTimeMillis(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, qRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteQuestionFromBank(userId: String, questionId: String): Result<Unit> {
    val qRef =
      db.collection("users").document(userId).collection("questionBank").document(questionId)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      qRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, qRef.path)
      Result.failure(e)
    }
  }

  // --- AI TUTOR MESSAGES ---

  fun observeTutorMessages(userId: String): Flow<List<TutorMessage>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "users/$userId/tutorMessages"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("tutorMessages")
        .snapshots()
        .map { snap ->
          snap
            .toObjects(TutorMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun saveTutorMessage(
    userId: String,
    role: String,
    text: String,
    subjectContext: String,
  ): Result<Unit> {
    val msgRef = db.collection("users").document(userId).collection("tutorMessages").document()
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanText = text.trim().take(8000)
      if (cleanText.isBlank()) return Result.success(Unit)
      msgRef
        .set(
          mapOf(
            "userId" to uid,
            "role" to if (role == "model") "model" else "user",
            "text" to cleanText,
            "subjectContext" to subjectContext.trim().take(60),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      if (role != "model") {
        recordDailyStudyPulse(uid, 1L, subject = subjectContext)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, msgRef.path)
      Result.failure(e)
    }
  }

  suspend fun clearTutorHistory(userId: String): Result<Unit> {
    val path = "users/$userId/tutorMessages"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val docs = db.collection("users").document(userId).collection("tutorMessages").get().await()
      val batch = db.batch()
      docs.documents.forEach { batch.delete(it.reference) }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- COLLABORATIVE GROUP STUDY SESSIONS ---

  fun observeMyStudySessions(userId: String): Flow<List<StudySession>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "studySessions"
    emitAll(
      db.collection("studySessions")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap
            .toObjects(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  fun observeStudySession(sessionId: String): Flow<StudySession?> = flow {
    val uid = requireUserId()
    val path = "studySessions/$sessionId"
    emitAll(
      db.collection("studySessions")
        .document(sessionId)
        .snapshots()
        .map { snap ->
          if (snap.exists()) {
            snap.toObject(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .logFirestoreErrors(uid, OperationType.GET, path)
    )
  }

  fun observeGroupMessages(sessionId: String, userId: String): Flow<List<GroupMessage>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "studySessions/$sessionId/messages"
    emitAll(
      db.collection("studySessions")
        .document(sessionId)
        .collection("messages")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap
            .toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  fun observeSharedCards(sessionId: String, userId: String): Flow<List<SharedFlashcard>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "studySessions/$sessionId/sharedCards"
    emitAll(
      db.collection("studySessions")
        .document(sessionId)
        .collection("sharedCards")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap
            .toObjects(SharedFlashcard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun createStudySession(
    hostName: String,
    title: String,
    subject: String,
    focusGoal: String,
    timerMinutes: Long,
    sharedDeckTitle: String,
  ): Result<String> {
    val code = generateJoinCode()
    val docRef = db.collection("studySessions").document(code)
    return try {
      val uid = requireUserId()
      val cleanHost = hostName.trim().ifBlank { "Host" }.take(60)
      val cleanTitle = title.trim().take(80)
      require(cleanTitle.isNotBlank()) { "Session title is required." }
      val cleanSubject = subject.trim().ifBlank { "General" }.take(40)

      docRef
        .set(
          mapOf(
            "hostId" to uid,
            "hostName" to cleanHost,
            "title" to cleanTitle,
            "subject" to cleanSubject,
            "joinCode" to code,
            "focusGoal" to focusGoal.trim().take(160),
            "status" to "active",
            "memberUids" to listOf(uid),
            "memberNames" to listOf(cleanHost),
            "timerRunning" to false,
            "timerDurationMinutes" to timerMinutes.coerceIn(5L, 120L),
            "timerStartedAtMillis" to 0L,
            "sharedDeckTitle" to sharedDeckTitle.trim().take(80),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      // Post welcome system note
      docRef
        .collection("messages")
        .document()
        .set(
          mapOf(
            "sessionId" to code,
            "senderId" to uid,
            "senderName" to cleanHost,
            "text" to "$cleanHost started study room $code. Share the code with classmates!",
            "kind" to "system",
            "memberUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()

      Result.success(code)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun joinStudySessionByCode(rawCode: String, memberName: String): Result<String> {
    val code = rawCode.trim().uppercase()
    val docRef = db.collection("studySessions").document(code)
    return try {
      val uid = requireUserId()
      require(code.matches(Regex("^[A-Z0-9]{6}$"))) { "Enter a valid 6-character room code." }
      val snap = docRef.get().await()
      if (!snap.exists()) {
        return Result.failure(IllegalArgumentException("No study room found for code $code."))
      }
      val session =
        snap.toObject(StudySession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          ?: return Result.failure(IllegalStateException("Could not read study room."))
      if (session.status != "active") {
        return Result.failure(IllegalStateException("Study room $code has already ended."))
      }
      if (uid !in session.memberUids) {
        if (session.memberUids.size >= 20) {
          return Result.failure(IllegalStateException("Study room $code is full (max 20 members)."))
        }
        val cleanName = memberName.trim().ifBlank { "Student" }.take(60)
        val newUids = session.memberUids + uid
        val newNames = session.memberNames + cleanName
        docRef
          .update(
            mapOf(
              "memberUids" to newUids,
              "memberNames" to newNames,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()

        docRef
          .collection("messages")
          .document()
          .set(
            mapOf(
              "sessionId" to code,
              "senderId" to uid,
              "senderName" to cleanName,
              "text" to "$cleanName joined the study session.",
              "kind" to "system",
              "memberUids" to newUids,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(code)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun toggleSessionTimer(session: StudySession, start: Boolean): Result<Unit> {
    val docRef = db.collection("studySessions").document(session.id)
    return try {
      requireUserId()
      docRef
        .update(
          mapOf(
            "timerRunning" to start,
            "timerStartedAtMillis" to if (start) System.currentTimeMillis() else 0L,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun endStudySession(sessionId: String): Result<Unit> {
    val docRef = db.collection("studySessions").document(sessionId)
    return try {
      requireUserId()
      docRef
        .update(
          mapOf(
            "status" to "completed",
            "timerRunning" to false,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun sendGroupMessage(
    session: StudySession,
    senderName: String,
    text: String,
    kind: String = "chat",
  ): Result<Unit> {
    val msgRef =
      db.collection("studySessions").document(session.id).collection("messages").document()
    return try {
      val uid = requireUserId()
      val cleanText = text.trim().take(1000)
      require(cleanText.isNotBlank()) { "Message cannot be empty." }
      val members = if (uid in session.memberUids) session.memberUids else session.memberUids + uid
      msgRef
        .set(
          mapOf(
            "sessionId" to session.id,
            "senderId" to uid,
            "senderName" to senderName.trim().ifBlank { "Student" }.take(60),
            "text" to cleanText,
            "kind" to kind,
            "memberUids" to members,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      if (kind != "system") {
        recordDailyStudyPulse(uid, 1L, subject = session.subject)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, msgRef.path)
      Result.failure(e)
    }
  }

  suspend fun shareCardToSession(
    session: StudySession,
    authorName: String,
    front: String,
    back: String,
    subject: String,
  ): Result<Unit> {
    val cardRef =
      db.collection("studySessions").document(session.id).collection("sharedCards").document()
    return try {
      val uid = requireUserId()
      val cleanFront = front.trim().take(400)
      val cleanBack = back.trim().take(800)
      require(cleanFront.isNotBlank() && cleanBack.isNotBlank()) {
        "Question and answer are required."
      }
      val members = if (uid in session.memberUids) session.memberUids else session.memberUids + uid
      cardRef
        .set(
          mapOf(
            "sessionId" to session.id,
            "authorId" to uid,
            "authorName" to authorName.trim().ifBlank { "Student" }.take(60),
            "front" to cleanFront,
            "back" to cleanBack,
            "subject" to subject.trim().ifBlank { session.subject }.take(40),
            "memberUids" to members,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      recordDailyStudyPulse(uid, 1L, subject = subject.trim().ifBlank { session.subject })
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, cardRef.path)
      Result.failure(e)
    }
  }

  fun observeGroupQuizChallenges(
    sessionId: String,
    userId: String,
  ): Flow<List<GroupQuizChallenge>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "studySessions/$sessionId/quizChallenges"
    emitAll(
      db.collection("studySessions")
        .document(sessionId)
        .collection("quizChallenges")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap
            .toObjects(
              GroupQuizChallenge::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  fun observeGroupQuizResponses(
    sessionId: String,
    userId: String,
  ): Flow<List<GroupQuizResponse>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "studySessions/$sessionId/quizResponses"
    emitAll(
      db.collection("studySessions")
        .document(sessionId)
        .collection("quizResponses")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
          snap
            .toObjects(
              GroupQuizResponse::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
        .logFirestoreErrors(uid, OperationType.LIST, path)
    )
  }

  suspend fun postGroupQuizBatch(
    session: StudySession,
    authorName: String,
    topic: String,
    questions: List<QuizQuestion>,
  ): Result<Int> {
    val colRef =
      db.collection("studySessions").document(session.id).collection("quizChallenges")
    return try {
      val uid = requireUserId()
      val cleanAuthor = authorName.trim().ifBlank { "Student" }.take(60)
      val cleanSubject = session.subject.trim().ifBlank { "General" }.take(40)
      val cleanTopic = topic.trim().ifBlank { session.subject }.take(80)
      val members = if (uid in session.memberUids) session.memberUids else session.memberUids + uid

      val validQuestions =
        questions.mapNotNull { q ->
          val cleanQ = q.question.trim().take(600)
          val cleanOpts = q.options.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(4)
          if (cleanQ.length < 3 || cleanOpts.size < 2) null
          else {
            Triple(
              cleanQ,
              cleanOpts,
              q.correctIndex.coerceIn(0, cleanOpts.size - 1).toLong(),
            ) to q
          }
        }
      require(validQuestions.isNotEmpty()) { "No valid challenge questions to share." }

      val batch = db.batch()
      validQuestions.forEach { (core, raw) ->
        val (cleanQ, cleanOpts, safeIdx) = core
        val docRef = colRef.document()
        batch.set(
          docRef,
          mapOf(
            "sessionId" to session.id,
            "authorId" to uid,
            "authorName" to cleanAuthor,
            "subject" to cleanSubject,
            "topic" to raw.subtopic.trim().ifBlank { cleanTopic }.take(80),
            "question" to cleanQ,
            "options" to cleanOpts,
            "correctIndex" to safeIdx,
            "explanation" to
              raw.explanation.trim().ifBlank { "Discuss this answer with your study group." }.take(800),
            "difficulty" to raw.difficulty.toLong().coerceIn(1L, 3L),
            "memberUids" to members,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(validQuestions.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, colRef.path)
      Result.failure(e)
    }
  }

  suspend fun submitGroupQuizAnswer(
    session: StudySession,
    challenge: GroupQuizChallenge,
    responderName: String,
    selectedIndex: Int,
  ): Result<Boolean> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("Sign in required."))
    val responseId = "${challenge.id}_$uid".take(128)
    val respRef =
      db.collection("studySessions")
        .document(session.id)
        .collection("quizResponses")
        .document(responseId)
    return try {
      requireUserId()
      val existing = respRef.get().await()
      if (existing.exists()) {
        val prevCorrect = existing.getBoolean("isCorrect") ?: false
        return Result.success(prevCorrect)
      }
      val safeIdx = selectedIndex.coerceIn(0, (challenge.options.size - 1).coerceAtLeast(0))
      val isCorrect = safeIdx.toLong() == challenge.correctIndex
      val members =
        (challenge.memberUids + session.memberUids + uid).distinct().take(20)
      respRef
        .set(
          mapOf(
            "sessionId" to session.id,
            "challengeId" to challenge.id,
            "responderId" to uid,
            "responderName" to responderName.trim().ifBlank { "Student" }.take(60),
            "selectedIndex" to safeIdx.toLong(),
            "isCorrect" to isCorrect,
            "memberUids" to members,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      recordDailyStudyPulse(uid, 1L, subject = challenge.subject.ifBlank { session.subject })
      Result.success(isCorrect)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, respRef.path)
      Result.failure(e)
    }
  }

  /**
   * When a new member joins an active study session, existing members automatically sync
   * `memberUids` on prior messages, shared cards, quiz challenges, and responses so the newcomer
   * can view full room context.
   */
  suspend fun syncSessionMemberAccess(session: StudySession) {
    val uid = auth.currentUser?.uid ?: return
    if (uid !in session.memberUids) return
    try {
      val sessionDoc = db.collection("studySessions").document(session.id)
      val collections = listOf("messages", "sharedCards", "quizChallenges", "quizResponses")
      val batch = db.batch()
      var hasUpdates = false
      for (colName in collections) {
        val docs = sessionDoc.collection(colName).whereArrayContains("memberUids", uid).get().await()
        docs.documents.forEach { doc ->
          val existingMembers =
            (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
          if (!existingMembers.containsAll(session.memberUids)) {
            val merged = (existingMembers + session.memberUids).distinct().take(20)
            batch.update(
              doc.reference,
              mapOf("memberUids" to merged, "updatedAt" to FieldValue.serverTimestamp()),
            )
            hasUpdates = true
          }
        }
      }
      if (hasUpdates) {
        batch.commit().await()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Non-critical background sync
    }
  }

  private fun generateJoinCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return (1..6).map { chars.random() }.joinToString("")
  }
}
