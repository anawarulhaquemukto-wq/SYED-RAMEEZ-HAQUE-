package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.Flashcard
import com.example.model.FlashcardDeck
import com.example.model.GeneratedFlashcardDraft
import com.example.model.GroupMessage
import com.example.model.QuizBankQuestion
import com.example.model.QuizQuestion
import com.example.model.QuizResult
import com.example.model.SharedFlashcard
import com.example.model.StudyMode
import com.example.model.StudySession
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
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanFront = front.trim().take(400)
      val cleanBack = back.trim().take(800)
      require(cleanFront.isNotBlank() && cleanBack.isNotBlank()) { "Front and back are required." }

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
          "nextReviewAtMillis" to System.currentTimeMillis(),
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
   * Grades a flashcard using spaced repetition (quality: 0=Again, 1=Hard, 2=Good, 3=Easy)
   * and updates deck + user review counters.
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
    return try {
      val uid = requireUserId()
      check(uid == userId)

      val newMastery =
        when (quality) {
          0 -> 1L // Reset to Learning
          1 -> (card.masteryLevel).coerceIn(1L, 4L)
          2 -> (card.masteryLevel + 1L).coerceIn(2L, 5L)
          else -> (card.masteryLevel + 2L).coerceIn(3L, 5L)
        }
      val intervalMillis =
        when (quality) {
          0 -> 60_000L * 5L // 5 min
          1 -> 60_000L * 60L * 6L // 6 hours
          2 -> 86_400_000L * (1L shl (newMastery - 1).toInt().coerceAtMost(4)) // 1-16 days
          else -> 86_400_000L * 4L * newMastery
        }
      val isCorrect = quality >= 2
      val nextReviewAt = System.currentTimeMillis() + intervalMillis

      val updatedMasteredCount =
        allDeckCards.count { c ->
          val m = if (c.id == card.id) newMastery else c.masteryLevel
          m >= 4L
        }.toLong()

      val totalCorrect =
        allDeckCards.sumOf { c ->
          if (c.id == card.id) c.correctCount + (if (isCorrect) 1L else 0L) else c.correctCount
        }
      val totalReviews =
        allDeckCards.sumOf { c -> if (c.id == card.id) c.reviewCount + 1L else c.reviewCount }
      val accuracy =
        if (totalReviews > 0L) ((totalCorrect * 100L) / totalReviews).coerceIn(0L, 100L) else 0L

      val batch = db.batch()
      batch.update(
        cardRef,
        mapOf(
          "masteryLevel" to newMastery,
          "reviewCount" to FieldValue.increment(1L),
          "correctCount" to FieldValue.increment(if (isCorrect) 1L else 0L),
          "nextReviewAtMillis" to nextReviewAt,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.update(
        deckRef,
        mapOf(
          "masteredCount" to updatedMasteredCount,
          "lastAccuracyPercent" to accuracy,
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.update(
        userRef,
        mapOf(
          "totalCardsReviewed" to FieldValue.increment(1L),
          "totalStudyMinutes" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, cardRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> {
    val deckRef = db.collection("users").document(userId).collection("decks").document(deckId)
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cards = deckRef.collection("cards").get().await()
      val batch = db.batch()
      cards.documents.forEach { batch.delete(it.reference) }
      batch.delete(deckRef)
      batch.commit().await()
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

      val batch = db.batch()
      batch.set(
        resultRef,
        mapOf(
          "userId" to uid,
          "subject" to subject.trim().ifBlank { "General" }.take(40),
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
      batch.update(
        userRef,
        mapOf(
          "totalQuizzesCompleted" to FieldValue.increment(1L),
          "totalStudyMinutes" to FieldValue.increment(addedMinutes),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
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
    return saveQuestionsToBank(userId, subject, topic, listOf(draft)).map { list ->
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
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, cardRef.path)
      Result.failure(e)
    }
  }

  /**
   * When a new member joins an active study session, existing members automatically sync
   * `memberUids` on prior messages and shared cards so the newcomer can view full room context.
   */
  suspend fun syncSessionMemberAccess(session: StudySession) {
    val uid = auth.currentUser?.uid ?: return
    if (uid !in session.memberUids) return
    try {
      val msgs =
        db.collection("studySessions")
          .document(session.id)
          .collection("messages")
          .whereArrayContains("memberUids", uid)
          .get()
          .await()
      val cards =
        db.collection("studySessions")
          .document(session.id)
          .collection("sharedCards")
          .whereArrayContains("memberUids", uid)
          .get()
          .await()

      val batch = db.batch()
      var hasUpdates = false
      msgs.documents.forEach { doc ->
        val existingMembers = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (!existingMembers.containsAll(session.memberUids)) {
          val merged = (existingMembers + session.memberUids).distinct().take(20)
          batch.update(
            doc.reference,
            mapOf("memberUids" to merged, "updatedAt" to FieldValue.serverTimestamp()),
          )
          hasUpdates = true
        }
      }
      cards.documents.forEach { doc ->
        val existingMembers = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (!existingMembers.containsAll(session.memberUids)) {
          val merged = (existingMembers + session.memberUids).distinct().take(20)
          batch.update(
            doc.reference,
            mapOf("memberUids" to merged, "updatedAt" to FieldValue.serverTimestamp()),
          )
          hasUpdates = true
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
