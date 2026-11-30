package com.example.data

import android.util.Log
import com.example.core.ensureFreshAppCheckToken
import com.example.model.FlashcardDeck
import com.example.model.GeneratedFlashcardDraft
import com.example.model.GeneratedQuiz
import com.example.model.PersonalizedStudyPlan
import com.example.model.QuizQuestion
import com.example.model.QuizResult
import com.example.model.StudyMode
import com.example.model.StudyRecommendation
import com.example.model.SubjectProgressSummary
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiTutorRepository"
private const val DEFAULT_MODEL = "gemini-3.8-flash"
private const val FAST_MODEL = "gemini-3.5-flash-lite"
private const val AI_TIMEOUT_MS = 60_000L
private const val FIRST_ATTEMPT_TIMEOUT_MS = 25_000L
private const val RETRY_ATTEMPT_TIMEOUT_MS = 35_000L

class AiTutorRepository {

  private val chatModel by lazy {
    Firebase.ai.generativeModel(modelName = DEFAULT_MODEL)
  }

  private val quizSchema =
    Schema.obj(
      properties =
        mapOf(
          "title" to Schema.string(description = "Short descriptive title for the quiz"),
          "questions" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "question" to Schema.string(description = "Clear multiple-choice question"),
                      "options" to
                        Schema.array(
                          items = Schema.string(),
                          description = "Exactly 4 answer options",
                        ),
                      "correctIndex" to
                        Schema.integer(description = "Zero-based index (0 to 3) of the right option"),
                      "explanation" to
                        Schema.string(description = "Concise explanation of why the answer is right"),
                      "subtopic" to
                        Schema.string(description = "Specific subtopic tested by this question"),
                      "difficulty" to
                        Schema.integer(description = "Difficulty tier: 1 (Foundation), 2 (Core), or 3 (Challenge)"),
                    )
                ),
              description = "List of quiz questions",
            ),
        )
    )

  private val quizModel by lazy {
    Firebase.ai.generativeModel(
      modelName = DEFAULT_MODEL,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = quizSchema
          temperature = 0.4f
          maxOutputTokens = 2048
        },
    )
  }

  private val flashcardDeckSchema =
    Schema.obj(
      properties =
        mapOf(
          "cards" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "front" to Schema.string(description = "Question, term, or prompt"),
                      "back" to Schema.string(description = "Clear, accurate answer or definition"),
                      "hint" to Schema.string(description = "Short memory cue or mnemonic"),
                    )
                ),
              description = "List of study flashcards",
            )
        )
    )

  private val flashcardModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FAST_MODEL,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = flashcardDeckSchema
          temperature = 0.5f
          maxOutputTokens = 2048
        },
    )
  }

  private val studyPlanSchema =
    Schema.obj(
      properties =
        mapOf(
          "summary" to
            Schema.string(
              description = "2-sentence personalized coaching summary referencing the student's class, subjects, and progress"
            ),
          "recommendedModeKey" to
            Schema.enumeration(
              values = listOf("spaced_repetition", "active_recall", "quiz_drill", "mixed"),
              description = "Best study mode key for the student right now",
            ),
          "focusSubject" to
            Schema.string(description = "The single subject needing highest priority right now"),
          "recommendations" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "modeKey" to
                        Schema.enumeration(
                          values = listOf("spaced_repetition", "active_recall", "quiz_drill", "mixed")
                        ),
                      "title" to Schema.string(description = "Short actionable strategy title"),
                      "subjectFocus" to Schema.string(description = "Target subject or topic"),
                      "reason" to
                        Schema.string(
                          description = "Why this fits their progress data, quiz scores, or deck mastery"
                        ),
                      "actionMinutes" to Schema.integer(description = "Suggested duration in minutes"),
                    )
                ),
              description = "3 tailored study strategy recommendations the student can choose from",
            ),
        )
    )

  private val studyPlanModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FAST_MODEL,
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = studyPlanSchema
          temperature = 0.4f
          maxOutputTokens = 1024
        },
    )
  }

  private fun isAppCheckException(error: Throwable): Boolean =
    generateSequence(error) { it.cause }
      .any { cause ->
        val msg = cause.message.orEmpty().lowercase()
        msg.contains("app check") ||
          msg.contains("appcheck") ||
          msg.contains("attestation") ||
          msg.contains("403")
      }

  private suspend fun prepareAppCheck(forceRefresh: Boolean = false) {
    ensureFreshAppCheckToken(forceRefresh = forceRefresh).onFailure { err ->
      Log.w(TAG, "Pre-flight App Check check did not succeed yet: ${err.localizedMessage}")
    }
  }

  private fun formatAiException(error: Exception): Exception {
    if (isAppCheckException(error)) {
      return IllegalStateException(
        "Firebase App Check token is invalid. Try restarting StudyPulse from AI Studio or installing the latest signed APK.",
        error,
      )
    }
    return error
  }

  private suspend fun collectStreamedJson(model: GenerativeModel, prompt: String, timeoutMs: Long): String {
    val buffer = StringBuilder()
    withTimeout(timeoutMs) {
      model.generateContentStream(prompt).collect { chunk ->
        val textPart = chunk.text.orEmpty()
        if (textPart.isNotEmpty()) {
          buffer.append(textPart)
        }
      }
    }
    return buffer.toString()
  }

  private suspend fun generateStructuredJson(model: GenerativeModel, prompt: String, label: String): String =
    withContext(Dispatchers.IO) {
      prepareAppCheck(forceRefresh = false)
      try {
        collectStreamedJson(model, prompt, FIRST_ATTEMPT_TIMEOUT_MS)
      } catch (firstTimeout: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.w(TAG, "$label initial attempt timed out after ${FIRST_ATTEMPT_TIMEOUT_MS}ms; retrying once", firstTimeout)
        try {
          collectStreamedJson(model, prompt, RETRY_ATTEMPT_TIMEOUT_MS)
        } catch (retryErr: Exception) {
          if (retryErr is CancellationException) throw retryErr
          throw formatAiException(retryErr)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (isAppCheckException(e)) {
          currentCoroutineContext().ensureActive()
          Log.w(TAG, "$label hit App Check error; forcing token refresh and retrying once.", e)
          prepareAppCheck(forceRefresh = true)
          try {
            collectStreamedJson(model, prompt, RETRY_ATTEMPT_TIMEOUT_MS)
          } catch (retryErr: Exception) {
            if (retryErr is CancellationException) throw retryErr
            throw formatAiException(retryErr)
          }
        } else {
          throw e
        }
      }
    }

  fun buildStudentContextSummary(
    profile: UserProfile?,
    decks: List<FlashcardDeck>,
    quizResults: List<QuizResult>,
    subjectSummaries: List<SubjectProgressSummary>,
  ): String {
    val grade = profile?.gradeLevel ?: "Class 10"
    val subjects = profile?.subjects?.joinToString(", ") ?: "General Studies"
    val preferredMode = StudyMode.fromKey(profile?.preferredStudyMode).label
    val deckStats =
      if (decks.isEmpty()) "No flashcard decks created yet."
      else
        decks.take(8).joinToString("; ") {
          "${it.title} (${it.subject}: ${it.masteredCount}/${it.cardCount} mastered, ${it.lastAccuracyPercent}% acc)"
        }
    val quizStats =
      if (quizResults.isEmpty()) "No quizzes completed yet."
      else
        quizResults.take(8).joinToString("; ") {
          "${it.subject} - ${it.topic}: ${it.scorePercent}% (${it.correctCount}/${it.totalQuestions}), weak: ${
            it.weakTopics.ifEmpty { listOf("none") }.joinToString(", ")
          }"
        }
    val summaryStats =
      if (subjectSummaries.isEmpty()) ""
      else
        subjectSummaries.joinToString("; ") {
          "${it.subject}: avg quiz ${it.averageQuizPercent}%, cards mastered ${it.masteredCards}/${it.totalCards}, weak topics [${it.weakTopics.joinToString(", ")}]"
        }

    return """
      Student Profile:
      - Name: ${profile?.displayName ?: "Student"}
      - Class/Grade Level: $grade
      - Enrolled Subjects: $subjects
      - Preferred Study Mode: $preferredMode
      - Daily Goal: ${profile?.dailyGoalMinutes ?: 30} min | Cards Reviewed: ${profile?.totalCardsReviewed ?: 0} | Quizzes Completed: ${profile?.totalQuizzesCompleted ?: 0}
      - Flashcard Decks: $deckStats
      - Recent Quiz Results: $quizStats
      - Subject Mastery Summary: $summaryStats
    """.trimIndent()
  }

  fun streamTutorResponse(
    question: String,
    subjectContext: String,
    studentContext: String,
    history: List<TutorMessage>,
  ): Flow<String> =
    flow {
      val recentHistory: List<Content> =
        history.takeLast(14).map { msg ->
          content(role = if (msg.role == "model") "model" else "user") { text(msg.text) }
        }

      val systemDirective =
        """
        You are StudyPulse Bot, a warm, conversational, and encouraging AI study chatbot for students in Class 1 through Class 12.
        Behave like a real chat partner — NOT a textbook or long essay generator:
        1. Reply in natural, conversational turns (usually 2–4 short sentences or concise bullet steps, easy to scan on a phone). Expand only if the student asks for full notes or a deep dive.
        2. Adapt vocabulary, tone, and examples to the student's grade level (Class 1–12), enrolled subjects, and recent quiz/flashcard performance below.
        3. Engage in two-way dialogue: end most messages with a brief, natural follow-up question or prompt (e.g. checking understanding, offering a practice question, or asking which step they want to tackle next).
        4. If the student asks what to study, reference their real weak topics, quiz scores, or card mastery.

        $studentContext
        Current Subject Focus: ${subjectContext.ifBlank { "All Subjects" }}
        """.trimIndent()

      val chatHistory =
        listOf(
          content("user") { text(systemDirective) },
          content("model") {
            text(
              "Hey! Got it — I'm ready to chat with you about your classes, explain tough concepts simply, and quiz you along the way."
            )
          },
        ) + recentHistory

      prepareAppCheck(forceRefresh = false)
      val chat = chatModel.startChat(history = chatHistory)
      val buffer = StringBuilder()
      try {
        withTimeout(AI_TIMEOUT_MS) {
          try {
            chat.sendMessageStream(question).collect { chunk ->
              val part = chunk.text.orEmpty()
              if (part.isNotEmpty()) {
                buffer.append(part)
                emit(buffer.toString())
              }
            }
          } catch (e: Exception) {
            if (buffer.isEmpty() && isAppCheckException(e)) {
              currentCoroutineContext().ensureActive()
              Log.w(TAG, "Tutor stream hit App Check error; forcing token refresh and retrying once.", e)
              prepareAppCheck(forceRefresh = true)
              val retryChat = chatModel.startChat(history = chatHistory)
              retryChat.sendMessageStream(question).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                  buffer.append(part)
                  emit(buffer.toString())
                }
              }
            } else {
              throw e
            }
          }
        }
        if (buffer.isBlank()) {
          throw IllegalStateException("The AI tutor returned an empty response. Please try again.")
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Tutor stream timed out", e)
        throw IllegalStateException("AI tutor timed out after 60 seconds. Please try again.", e)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Tutor stream failed", e)
        throw formatAiException(e)
      }
    }.flowOn(Dispatchers.IO)

  suspend fun generatePersonalizedStudyPlan(
    studentContext: String,
    subjects: List<String>,
  ): Result<PersonalizedStudyPlan> {
    return try {
      val prompt =
        """
        Analyze this student's class level, subjects, flashcard mastery, and quiz performance.
        Recommend the most effective ways for them to study right now, giving 3 concise, actionable choices they can pick from.
        Subjects available: ${subjects.joinToString(", ")}.

        $studentContext
        """.trimIndent()

      val jsonText = generateStructuredJson(studyPlanModel, prompt, "Study plan")
      if (jsonText.isBlank()) {
        throw IllegalStateException("Study plan generator returned empty output.")
      }
      val json = JSONObject(jsonText)
      val recsJson = json.getJSONArray("recommendations")
      val recs =
        (0 until recsJson.length()).map { idx ->
          val item = recsJson.getJSONObject(idx)
          StudyRecommendation(
            modeKey = item.optString("modeKey", StudyMode.MIXED.key),
            title = item.optString("title", "Targeted Review"),
            subjectFocus = item.optString("subjectFocus", subjects.firstOrNull() ?: "General"),
            reason = item.optString("reason", "Aligned with your current progress."),
            actionMinutes = item.optInt("actionMinutes", 15).coerceIn(5, 60),
          )
        }
      Result.success(
        PersonalizedStudyPlan(
          summary = json.optString("summary", "Focus on your priority subject today."),
          recommendedModeKey = json.optString("recommendedModeKey", StudyMode.MIXED.key),
          focusSubject = json.optString("focusSubject", subjects.firstOrNull() ?: "General"),
          recommendations = recs,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Study plan timed out", e)
      Result.failure(IllegalStateException("Study plan generation timed out. Please try again.", e))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Study plan generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateQuiz(
    subject: String,
    topic: String,
    gradeLevel: String,
    questionCount: Int,
    weakTopics: List<String>,
  ): Result<GeneratedQuiz> {
    return try {
      val count = questionCount.coerceIn(3, 10)
      val weakHint =
        if (weakTopics.isNotEmpty()) {
          "Prioritize these weak subtopics the student struggled with recently: ${weakTopics.joinToString(", ")}."
        } else {
          ""
        }
      val prompt =
        """
        Create a $count-question multiple-choice quiz for a $gradeLevel student studying "$subject" on the topic "$topic".
        $weakHint
        Balance difficulty across tiers: 1 (Foundation), 2 (Core), and 3 (Challenge).
        Each question must have exactly 4 plausible options, a valid correctIndex (0-3), a helpful explanation, a concise subtopic name, and a difficulty integer (1, 2, or 3).
        """.trimIndent()

      val jsonText = generateStructuredJson(quizModel, prompt, "Quiz generation")
      if (jsonText.isBlank()) {
        throw IllegalStateException("Quiz generator returned empty output.")
      }
      val json = JSONObject(jsonText)
      val questionsJson = json.getJSONArray("questions")
      val questions =
        (0 until questionsJson.length()).mapNotNull { idx ->
          val qObj = questionsJson.getJSONObject(idx)
          val optsArr = qObj.getJSONArray("options")
          val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
          if (opts.size < 2) null
          else {
            QuizQuestion(
              question = qObj.getString("question"),
              options = opts.take(4),
              correctIndex = qObj.getInt("correctIndex").coerceIn(0, opts.size - 1),
              explanation = qObj.optString("explanation", "Review this concept in your notes."),
              subtopic = qObj.optString("subtopic", topic),
              difficulty = qObj.optInt("difficulty", 2).coerceIn(1, 3),
            )
          }
        }
      if (questions.isEmpty()) {
        throw IllegalStateException("No valid quiz questions were generated.")
      }
      Result.success(
        GeneratedQuiz(
          title = json.optString("title", "$subject: $topic"),
          subject = subject,
          topic = topic,
          questions = questions,
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Quiz generation timed out", e)
      Result.failure(IllegalStateException("Quiz generation timed out. Please try again.", e))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Quiz generation failed", e)
      Result.failure(e)
    }
  }

  suspend fun generateFlashcards(
    subject: String,
    topic: String,
    gradeLevel: String,
    count: Int = 6,
  ): Result<List<GeneratedFlashcardDraft>> {
    return try {
      val targetCount = count.coerceIn(3, 12)
      val prompt =
        """
        Generate $targetCount high-yield study flashcards for a $gradeLevel student studying "$subject" on "$topic".
        Each card should have a clear prompt/question on the front, a concise memorable answer on the back, and a short memory hint.
        """.trimIndent()

      val jsonText = generateStructuredJson(flashcardModel, prompt, "Flashcard generation")
      if (jsonText.isBlank()) {
        throw IllegalStateException("Flashcard generator returned empty output.")
      }
      val json = JSONObject(jsonText)
      val cardsArr = json.getJSONArray("cards")
      val cards =
        (0 until cardsArr.length()).map { idx ->
          val cObj = cardsArr.getJSONObject(idx)
          GeneratedFlashcardDraft(
            front = cObj.getString("front"),
            back = cObj.getString("back"),
            hint = cObj.optString("hint", ""),
          )
        }
      if (cards.isEmpty()) {
        throw IllegalStateException("No flashcards were generated.")
      }
      Result.success(cards)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Flashcard generation timed out", e)
      Result.failure(
        IllegalStateException("Flashcard generation timed out. Please try again.", e)
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Flashcard generation failed", e)
      Result.failure(e)
    }
  }
}
