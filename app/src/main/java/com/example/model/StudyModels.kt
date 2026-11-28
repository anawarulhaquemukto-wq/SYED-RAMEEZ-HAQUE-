package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StudyMode(val key: String, val label: String, val tagline: String) {
  SPACED_REPETITION(
    key = "spaced_repetition",
    label = "Spaced Repetition",
    tagline = "Review due flashcards before memory fades",
  ),
  ACTIVE_RECALL(
    key = "active_recall",
    label = "Active Recall",
    tagline = "Test yourself without hints & explain concepts",
  ),
  QUIZ_DRILL(
    key = "quiz_drill",
    label = "Adaptive Quiz Drill",
    tagline = "Target weak topics with rapid practice questions",
  ),
  MIXED(
    key = "mixed",
    label = "Balanced Mix",
    tagline = "Blend flashcards, AI quizzes & tutor check-ins",
  );

  companion object {
    fun fromKey(raw: String?): StudyMode =
      entries.firstOrNull { it.key == raw } ?: SPACED_REPETITION
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val gradeLevel: String = "Class 10",
  val subjects: List<String> = listOf("Biology", "Mathematics", "History"),
  val preferredStudyMode: String = StudyMode.SPACED_REPETITION.key,
  val dailyGoalMinutes: Long = 30L,
  val totalCardsReviewed: Long = 0L,
  val totalQuizzesCompleted: Long = 0L,
  val totalStudyMinutes: Long = 0L,
  val streakDays: Long = 1L,
  val longestStreakDays: Long = 1L,
  val lastStudyEpochDay: Long = 0L,
  val todayStudyMinutes: Long = 0L,
  val recentStudyEpochDays: List<Long> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SubjectStreak(
  @DocumentId val id: String = "",
  val userId: String = "",
  val subject: String = "",
  val streakDays: Long = 0L,
  val longestStreakDays: Long = 0L,
  val lastStudyEpochDay: Long = 0L,
  val todayStudyMinutes: Long = 0L,
  val totalStudyMinutes: Long = 0L,
  val recentStudyEpochDays: List<Long> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FlashcardDeck(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val subject: String = "",
  val description: String = "",
  val cardCount: Long = 0L,
  val masteredCount: Long = 0L,
  val lastAccuracyPercent: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Flashcard(
  @DocumentId val id: String = "",
  val userId: String = "",
  val deckId: String = "",
  val front: String = "",
  val back: String = "",
  val hint: String = "",
  val masteryLevel: Long = 0L,
  val reviewCount: Long = 0L,
  val correctCount: Long = 0L,
  val nextReviewAtMillis: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReviewSchedule(
  @DocumentId val id: String = "",
  val userId: String = "",
  val deckId: String = "",
  val cardId: String = "",
  val subject: String = "",
  val deckTitle: String = "",
  val easeFactor: Double = 2.5,
  val intervalDays: Long = 0L,
  val intervalMinutes: Long = 1L,
  val repetitions: Long = 0L,
  val lapses: Long = 0L,
  val lastQuality: Long = 2L,
  val averagePerformance: Double = 0.0,
  val totalReviews: Long = 0L,
  val lastReviewedAtMillis: Long = 0L,
  val nextReviewAtMillis: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class QuizResult(
  @DocumentId val id: String = "",
  val userId: String = "",
  val subject: String = "",
  val topic: String = "",
  val quizTitle: String = "",
  val correctCount: Long = 0L,
  val totalQuestions: Long = 1L,
  val scorePercent: Long = 0L,
  val durationSeconds: Long = 0L,
  val weakTopics: List<String> = emptyList(),
  val studyMode: String = "quiz",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class QuizBankQuestion(
  @DocumentId val id: String = "",
  val userId: String = "",
  val subject: String = "",
  val topic: String = "",
  val subtopic: String = "",
  val question: String = "",
  val options: List<String> = emptyList(),
  val correctIndex: Long = 0L,
  val explanation: String = "",
  val difficulty: Long = 2L,
  val timesAnswered: Long = 0L,
  val timesCorrect: Long = 0L,
  val streak: Long = 0L,
  val lastAnsweredAtMillis: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TutorMessage(
  @DocumentId val id: String = "",
  val userId: String = "",
  val role: String = "user",
  val text: String = "",
  val subjectContext: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudySession(
  @DocumentId val id: String = "",
  val hostId: String = "",
  val hostName: String = "",
  val title: String = "",
  val subject: String = "",
  val joinCode: String = "",
  val focusGoal: String = "",
  val status: String = "active",
  val memberUids: List<String> = emptyList(),
  val memberNames: List<String> = emptyList(),
  val timerRunning: Boolean = false,
  val timerDurationMinutes: Long = 25L,
  val timerStartedAtMillis: Long = 0L,
  val sharedDeckTitle: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupMessage(
  @DocumentId val id: String = "",
  val sessionId: String = "",
  val senderId: String = "",
  val senderName: String = "",
  val text: String = "",
  val kind: String = "chat",
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SharedFlashcard(
  @DocumentId val id: String = "",
  val sessionId: String = "",
  val authorId: String = "",
  val authorName: String = "",
  val front: String = "",
  val back: String = "",
  val subject: String = "",
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupQuizChallenge(
  @DocumentId val id: String = "",
  val sessionId: String = "",
  val authorId: String = "",
  val authorName: String = "",
  val subject: String = "",
  val topic: String = "",
  val question: String = "",
  val options: List<String> = emptyList(),
  val correctIndex: Long = 0L,
  val explanation: String = "",
  val difficulty: Long = 2L,
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupQuizResponse(
  @DocumentId val id: String = "",
  val sessionId: String = "",
  val challengeId: String = "",
  val responderId: String = "",
  val responderName: String = "",
  val selectedIndex: Long = 0L,
  val isCorrect: Boolean = false,
  val memberUids: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

// AI-generated domain models (parsed from structured Gemini JSON)
data class QuizQuestion(
  val question: String,
  val options: List<String>,
  val correctIndex: Int,
  val explanation: String,
  val subtopic: String,
  val difficulty: Int = 2,
)

data class GeneratedQuiz(
  val title: String,
  val subject: String,
  val topic: String,
  val questions: List<QuizQuestion>,
)

data class GeneratedFlashcardDraft(
  val front: String,
  val back: String,
  val hint: String,
)

data class StudyRecommendation(
  val modeKey: String,
  val title: String,
  val subjectFocus: String,
  val reason: String,
  val actionMinutes: Int,
)

data class PersonalizedStudyPlan(
  val summary: String,
  val recommendedModeKey: String,
  val focusSubject: String,
  val recommendations: List<StudyRecommendation>,
)

data class SubjectProgressSummary(
  val subject: String,
  val deckCount: Int,
  val totalCards: Int,
  val masteredCards: Int,
  val averageQuizPercent: Int,
  val quizAttempts: Int,
  val weakTopics: List<String>,
)
