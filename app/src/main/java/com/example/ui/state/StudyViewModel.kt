package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LiveStreakSnapshot
import com.example.core.StreakDateUtils
import com.example.data.AiTutorRepository
import com.example.data.StudyRepository
import com.example.model.Flashcard
import com.example.model.FlashcardDeck
import com.example.model.GeneratedFlashcardDraft
import com.example.model.GeneratedQuiz
import com.example.model.GroupMessage
import com.example.model.GroupQuizChallenge
import com.example.model.GroupQuizResponse
import com.example.model.PersonalizedStudyPlan
import com.example.model.QuizBankQuestion
import com.example.model.QuizQuestion
import com.example.model.QuizResult
import com.example.model.ReviewSchedule
import com.example.model.SharedFlashcard
import com.example.model.StudyMode
import com.example.model.StudySession
import com.example.model.SubjectProgressSummary
import com.example.model.SubjectStreak
import com.example.model.TutorMessage
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>

  data class Success<T>(val data: T) : UiState<T>

  data class Error(val message: String) : UiState<Nothing>
}

sealed interface AsyncState<out T> {
  data object Idle : AsyncState<Nothing>

  data object Loading : AsyncState<Nothing>

  data class Success<T>(val data: T) : AsyncState<T>

  data class Error(val message: String) : AsyncState<Nothing>
}

data class ActiveQuizSession(
  val title: String,
  val subject: String,
  val topic: String,
  val sourceLabel: String,
  val questionPool: List<QuizBankQuestion>,
  val presentedQuestions: List<QuizBankQuestion>,
  val targetCount: Int,
  val targetDifficulty: Int = 2,
  val focusWeakTopics: Boolean = true,
  val knownWeakTopics: List<String> = emptyList(),
  val currentIndex: Int = 0,
  val selectedOptionIndex: Int? = null,
  val currentStreak: Int = 0,
  val adaptationNote: String = "",
  val answeredCorrectly: List<Boolean> = emptyList(),
  val missedSubtopics: List<String> = emptyList(),
  val startedAtMillis: Long = System.currentTimeMillis(),
  val isFinished: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModel(
  private val studyRepository: StudyRepository,
  private val aiRepository: AiTutorRepository,
  val currentUserId: String,
  val initialDisplayName: String,
) : ViewModel() {

  private fun <T> Flow<T>.toUiStateFlow(
    initial: UiState<T> = UiState.Loading,
    label: String,
  ): StateFlow<UiState<T>> =
    this.map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = initial,
      )

  val profileState: StateFlow<UiState<UserProfile?>> =
    studyRepository.observeUserProfile(currentUserId).toUiStateFlow(label = "profile")

  val decksState: StateFlow<UiState<List<FlashcardDeck>>> =
    studyRepository.observeDecks(currentUserId).toUiStateFlow(label = "flashcard decks")

  val quizResultsState: StateFlow<UiState<List<QuizResult>>> =
    studyRepository.observeQuizResults(currentUserId).toUiStateFlow(label = "progress results")

  val questionBankState: StateFlow<UiState<List<QuizBankQuestion>>> =
    studyRepository.observeQuestionBank(currentUserId).toUiStateFlow(label = "question bank")

  val tutorMessagesState: StateFlow<UiState<List<TutorMessage>>> =
    studyRepository.observeTutorMessages(currentUserId).toUiStateFlow(label = "tutor history")

  val studySessionsState: StateFlow<UiState<List<StudySession>>> =
    studyRepository.observeMyStudySessions(currentUserId).toUiStateFlow(label = "study sessions")

  val subjectStreaksState: StateFlow<UiState<List<SubjectStreak>>> =
    studyRepository.observeSubjectStreaks(currentUserId).toUiStateFlow(label = "subject streaks")

  val reviewSchedulesState: StateFlow<UiState<List<ReviewSchedule>>> =
    studyRepository.observeReviewSchedules(currentUserId).toUiStateFlow(label = "review schedules")

  private val _selectedDashboardSubject = MutableStateFlow(StreakDateUtils.ALL_SUBJECTS_FILTER)
  val selectedDashboardSubject: StateFlow<String> = _selectedDashboardSubject.asStateFlow()

  fun selectDashboardSubject(subject: String) {
    val clean = subject.trim().ifBlank { StreakDateUtils.ALL_SUBJECTS_FILTER }
    _selectedDashboardSubject.value = clean
  }

  // Active Deck selection & cards
  private val _selectedDeckId = MutableStateFlow<String?>(null)
  val selectedDeckId: StateFlow<String?> = _selectedDeckId.asStateFlow()

  val selectedDeckCardsState: StateFlow<UiState<List<Flashcard>>> =
    _selectedDeckId
      .flatMapLatest { deckId ->
        if (deckId.isNullOrBlank()) {
          flowOf<UiState<List<Flashcard>>>(UiState.Success(emptyList()))
        } else {
          studyRepository
            .observeDeckCards(currentUserId, deckId)
            .map<List<Flashcard>, UiState<List<Flashcard>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load cards"))
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  // Active Group Study Session selection
  private val _activeSessionId = MutableStateFlow<String?>(null)
  val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

  val activeGroupSessionState: StateFlow<UiState<StudySession?>> =
    _activeSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf<UiState<StudySession?>>(UiState.Success(null))
        } else {
          studyRepository
            .observeStudySession(sessionId)
            .map<StudySession?, UiState<StudySession?>> { session ->
              if (session != null) {
                viewModelScope.launch { studyRepository.syncSessionMemberAccess(session) }
              }
              UiState.Success(session)
            }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load room"))
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(null),
      )

  val groupMessagesState: StateFlow<UiState<List<GroupMessage>>> =
    _activeSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf<UiState<List<GroupMessage>>>(UiState.Success(emptyList()))
        } else {
          studyRepository
            .observeGroupMessages(sessionId, currentUserId)
            .map<List<GroupMessage>, UiState<List<GroupMessage>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load chat"))
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  val sharedCardsState: StateFlow<UiState<List<SharedFlashcard>>> =
    _activeSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf<UiState<List<SharedFlashcard>>>(UiState.Success(emptyList()))
        } else {
          studyRepository
            .observeSharedCards(sessionId, currentUserId)
            .map<List<SharedFlashcard>, UiState<List<SharedFlashcard>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(
                UiState.Error(
                  (firestoreError ?: error).localizedMessage ?: "Failed to load shared cards"
                )
              )
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  val groupQuizChallengesState: StateFlow<UiState<List<GroupQuizChallenge>>> =
    _activeSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf<UiState<List<GroupQuizChallenge>>>(UiState.Success(emptyList()))
        } else {
          studyRepository
            .observeGroupQuizChallenges(sessionId, currentUserId)
            .map<List<GroupQuizChallenge>, UiState<List<GroupQuizChallenge>>> {
              UiState.Success(it)
            }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(
                UiState.Error(
                  (firestoreError ?: error).localizedMessage ?: "Failed to load group challenges"
                )
              )
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  val groupQuizResponsesState: StateFlow<UiState<List<GroupQuizResponse>>> =
    _activeSessionId
      .flatMapLatest { sessionId ->
        if (sessionId.isNullOrBlank()) {
          flowOf<UiState<List<GroupQuizResponse>>>(UiState.Success(emptyList()))
        } else {
          studyRepository
            .observeGroupQuizResponses(sessionId, currentUserId)
            .map<List<GroupQuizResponse>, UiState<List<GroupQuizResponse>>> {
              UiState.Success(it)
            }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              emit(
                UiState.Error(
                  (firestoreError ?: error).localizedMessage ?: "Failed to load responses"
                )
              )
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(emptyList()),
      )

  private val _isGeneratingGroupQuiz = MutableStateFlow(false)
  val isGeneratingGroupQuiz: StateFlow<Boolean> = _isGeneratingGroupQuiz.asStateFlow()

  // Computed subject mastery summaries
  val subjectSummaries: StateFlow<List<SubjectProgressSummary>> =
    combine(profileState, decksState, quizResultsState) { profUi, decksUi, quizzesUi ->
        val profile = (profUi as? UiState.Success)?.data
        val decks = (decksUi as? UiState.Success)?.data.orEmpty()
        val quizzes = (quizzesUi as? UiState.Success)?.data.orEmpty()
        val allSubjects =
          (profile?.subjects.orEmpty() + decks.map { it.subject } + quizzes.map { it.subject })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        allSubjects.map { subject ->
          val subDecks = decks.filter { it.subject.equals(subject, ignoreCase = true) }
          val subQuizzes = quizzes.filter { it.subject.equals(subject, ignoreCase = true) }
          val totalCards = subDecks.sumOf { it.cardCount.toInt() }
          val mastered = subDecks.sumOf { it.masteredCount.toInt() }
          val avgQuiz =
            if (subQuizzes.isEmpty()) 0
            else subQuizzes.map { it.scorePercent.toInt() }.average().toInt()
          val weakTopics =
            subQuizzes
              .flatMap { it.weakTopics }
              .groupingBy { it }
              .eachCount()
              .entries
              .sortedByDescending { it.value }
              .map { it.key }
              .take(4)

          SubjectProgressSummary(
            subject = subject,
            deckCount = subDecks.size,
            totalCards = totalCards,
            masteredCards = mastered,
            averageQuizPercent = avgQuiz,
            quizAttempts = subQuizzes.size,
            weakTopics = weakTopics,
          )
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
      )

  val availableDashboardSubjects: StateFlow<List<String>> =
    combine(profileState, decksState, quizResultsState, subjectStreaksState) {
        profUi,
        decksUi,
        quizzesUi,
        streaksUi ->
        val profile = (profUi as? UiState.Success)?.data
        val decks = (decksUi as? UiState.Success)?.data.orEmpty()
        val quizzes = (quizzesUi as? UiState.Success)?.data.orEmpty()
        val streaks = (streaksUi as? UiState.Success)?.data.orEmpty()
        val combined =
          (profile?.subjects.orEmpty() +
              decks.map { it.subject } +
              quizzes.map { it.subject } +
              streaks.map { it.subject })
            .map { it.trim() }
            .filter { StreakDateUtils.isConcreteSubject(it) }
            .distinctBy { it.lowercase() }
        listOf(StreakDateUtils.ALL_SUBJECTS_FILTER) + combined
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = listOf(StreakDateUtils.ALL_SUBJECTS_FILTER),
      )

  val liveStreak: StateFlow<LiveStreakSnapshot> =
    profileState
      .map { profUi ->
        val profile = (profUi as? UiState.Success)?.data
        StreakDateUtils.buildLiveSnapshot(
          rawStreakDays = profile?.streakDays ?: 0L,
          rawLongestStreakDays = profile?.longestStreakDays ?: (profile?.streakDays ?: 0L),
          lastStudyEpochDay = profile?.lastStudyEpochDay ?: 0L,
          rawTodayMinutes = profile?.todayStudyMinutes ?: 0L,
          dailyGoalMinutes = profile?.dailyGoalMinutes ?: 30L,
          recentStudyEpochDays = profile?.recentStudyEpochDays.orEmpty(),
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue =
          StreakDateUtils.buildLiveSnapshot(
            rawStreakDays = 0L,
            rawLongestStreakDays = 0L,
            lastStudyEpochDay = 0L,
            rawTodayMinutes = 0L,
            dailyGoalMinutes = 30L,
            recentStudyEpochDays = emptyList(),
          ),
      )

  val filteredLiveStreak: StateFlow<LiveStreakSnapshot> =
    combine(
        combine(profileState, subjectStreaksState, selectedDashboardSubject) {
          profUi,
          streaksUi,
          selectedSubject ->
          Triple(profUi, streaksUi, selectedSubject)
        },
        combine(quizResultsState, tutorMessagesState, studySessionsState) {
          quizzesUi,
          tutorUi,
          sessionsUi ->
          Triple(quizzesUi, tutorUi, sessionsUi)
        },
      ) { (profUi, streaksUi, selectedSubject), (quizzesUi, tutorUi, sessionsUi) ->
        val profile = (profUi as? UiState.Success)?.data
        val goalMinutes = profile?.dailyGoalMinutes ?: 30L

        if (!StreakDateUtils.isConcreteSubject(selectedSubject)) {
          StreakDateUtils.buildLiveSnapshot(
            rawStreakDays = profile?.streakDays ?: 0L,
            rawLongestStreakDays = profile?.longestStreakDays ?: (profile?.streakDays ?: 0L),
            lastStudyEpochDay = profile?.lastStudyEpochDay ?: 0L,
            rawTodayMinutes = profile?.todayStudyMinutes ?: 0L,
            dailyGoalMinutes = goalMinutes,
            recentStudyEpochDays = profile?.recentStudyEpochDays.orEmpty(),
          )
        } else {
          val today = StreakDateUtils.currentLocalEpochDay()
          val subjectKey = StreakDateUtils.subjectDocKey(selectedSubject)
          val stored =
            (streaksUi as? UiState.Success)?.data?.firstOrNull {
              it.id == subjectKey || it.subject.equals(selectedSubject, ignoreCase = true)
            }

          val matchingQuizzes =
            (quizzesUi as? UiState.Success)?.data.orEmpty().filter {
              it.subject.equals(selectedSubject, ignoreCase = true)
            }
          val matchingTutor =
            (tutorUi as? UiState.Success)?.data.orEmpty().filter {
              it.role == "user" && it.subjectContext.equals(selectedSubject, ignoreCase = true)
            }
          val matchingSessions =
            (sessionsUi as? UiState.Success)?.data.orEmpty().filter {
              it.subject.equals(selectedSubject, ignoreCase = true)
            }

          val derivedDays =
            (matchingQuizzes.mapNotNull { q ->
                q.createdAt?.toDate()?.time?.let { StreakDateUtils.currentLocalEpochDay(it) }
              } +
                matchingTutor.mapNotNull { m ->
                  m.createdAt?.toDate()?.time?.let { StreakDateUtils.currentLocalEpochDay(it) }
                } +
                matchingSessions.mapNotNull { s ->
                  (s.updatedAt ?: s.createdAt)?.toDate()?.time?.let {
                    StreakDateUtils.currentLocalEpochDay(it)
                  }
                })
              .filter { it > 0L }

          val mergedRecentDays =
            (stored?.recentStudyEpochDays.orEmpty() + derivedDays)
              .filter { it > 0L }
              .distinct()
              .sorted()
              .takeLast(14)

          if (stored != null) {
            StreakDateUtils.buildLiveSnapshot(
              rawStreakDays = stored.streakDays,
              rawLongestStreakDays = stored.longestStreakDays,
              lastStudyEpochDay = stored.lastStudyEpochDay,
              rawTodayMinutes = stored.todayStudyMinutes,
              dailyGoalMinutes = goalMinutes,
              recentStudyEpochDays = mergedRecentDays,
              todayEpochDay = today,
              subjectLabel = selectedSubject,
              totalSubjectMinutes = stored.totalStudyMinutes,
            )
          } else {
            val (histCurrent, histLongest) =
              StreakDateUtils.computeHistoricalStreakFromDays(mergedRecentDays, today)
            val todayQuizMins =
              matchingQuizzes
                .filter { q ->
                  q.createdAt?.toDate()?.time?.let {
                    StreakDateUtils.currentLocalEpochDay(it) == today
                  } == true
                }
                .sumOf { (it.durationSeconds / 60L).coerceAtLeast(1L) }
            val lastDerivedDay = mergedRecentDays.maxOrNull() ?: 0L
            val totalHistMins =
              matchingQuizzes.sumOf { (it.durationSeconds / 60L).coerceAtLeast(1L) }

            StreakDateUtils.buildLiveSnapshot(
              rawStreakDays = histCurrent,
              rawLongestStreakDays = histLongest,
              lastStudyEpochDay = lastDerivedDay,
              rawTodayMinutes = todayQuizMins,
              dailyGoalMinutes = goalMinutes,
              recentStudyEpochDays = mergedRecentDays,
              todayEpochDay = today,
              subjectLabel = selectedSubject,
              totalSubjectMinutes = totalHistMins,
            )
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue =
          StreakDateUtils.buildLiveSnapshot(
            rawStreakDays = 0L,
            rawLongestStreakDays = 0L,
            lastStudyEpochDay = 0L,
            rawTodayMinutes = 0L,
            dailyGoalMinutes = 30L,
            recentStudyEpochDays = emptyList(),
          ),
      )

  // AI states
  private val _studyPlanState =
    MutableStateFlow<AsyncState<PersonalizedStudyPlan>>(AsyncState.Idle)
  val studyPlanState: StateFlow<AsyncState<PersonalizedStudyPlan>> = _studyPlanState.asStateFlow()

  private val _quizSession = MutableStateFlow<AsyncState<ActiveQuizSession>>(AsyncState.Idle)
  val quizSession: StateFlow<AsyncState<ActiveQuizSession>> = _quizSession.asStateFlow()

  private val _isGeneratingDeck = MutableStateFlow(false)
  val isGeneratingDeck: StateFlow<Boolean> = _isGeneratingDeck.asStateFlow()

  private val _streamingTutorText = MutableStateFlow<String?>(null)
  val streamingTutorText: StateFlow<String?> = _streamingTutorText.asStateFlow()

  private val _tutorError = MutableStateFlow<String?>(null)
  val tutorError: StateFlow<String?> = _tutorError.asStateFlow()

  private val _tutorSubjectContext = MutableStateFlow("All Subjects")
  val tutorSubjectContext: StateFlow<String> = _tutorSubjectContext.asStateFlow()

  private var lastTutorQuestion: String? = null

  private val _isSavingProfile = MutableStateFlow(false)
  val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }

  fun clearTutorError() {
    _tutorError.value = null
  }

  fun setTutorSubjectContext(subject: String) {
    _tutorSubjectContext.value = subject
  }

  // --- PROFILE & STUDY MODE ---

  fun saveProfile(
    displayName: String,
    gradeLevel: String,
    subjects: List<String>,
    preferredStudyMode: StudyMode,
    dailyGoalMinutes: Long,
    isNewProfile: Boolean,
    onDone: () -> Unit = {},
  ) {
    if (_isSavingProfile.value) return
    viewModelScope.launch {
      _isSavingProfile.value = true
      val result =
        studyRepository.saveUserProfile(
          userId = currentUserId,
          displayName = displayName,
          gradeLevel = gradeLevel,
          subjects = subjects,
          preferredStudyMode = preferredStudyMode,
          dailyGoalMinutes = dailyGoalMinutes,
          isNewProfile = isNewProfile,
        )
      _isSavingProfile.value = false
      result
        .onSuccess {
          _snackbarMessage.value = "Grade & subject preferences saved!"
          onDone()
          refreshPersonalizedStudyPlan()
        }
        .onFailure { err ->
          _snackbarMessage.value = err.localizedMessage ?: "Could not save preferences."
        }
    }
  }

  fun selectStudyMode(mode: StudyMode) {
    viewModelScope.launch {
      studyRepository
        .updatePreferredStudyMode(currentUserId, mode)
        .onSuccess { _snackbarMessage.value = "Switched study mode to ${mode.label}" }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not update mode" }
    }
  }

  private val _isLoggingStreakPulse = MutableStateFlow(false)
  val isLoggingStreakPulse: StateFlow<Boolean> = _isLoggingStreakPulse.asStateFlow()

  fun logDailyStudyPulse(
    minutes: Long = 5L,
    subject: String? = _selectedDashboardSubject.value,
  ) {
    if (_isLoggingStreakPulse.value) return
    viewModelScope.launch {
      _isLoggingStreakPulse.value = true
      val concreteSubject =
        subject?.trim()?.takeIf { StreakDateUtils.isConcreteSubject(it) }
      val alreadyStudiedToday = filteredLiveStreak.value.studiedToday
      studyRepository
        .recordDailyStudyPulse(
          userId = currentUserId,
          addedMinutes = minutes,
          subject = concreteSubject,
        )
        .onSuccess {
          _snackbarMessage.value =
            if (concreteSubject != null) {
              if (!alreadyStudiedToday) {
                "Ignited $concreteSubject streak! +${minutes}m logged."
              } else {
                "Logged +${minutes}m for $concreteSubject!"
              }
            } else {
              if (!alreadyStudiedToday) "Streak ignited! +${minutes}m logged for today."
              else "Logged +${minutes}m toward today's study goal!"
            }
        }
        .onFailure { err ->
          _snackbarMessage.value = err.localizedMessage ?: "Could not update study streak."
        }
      _isLoggingStreakPulse.value = false
    }
  }

  fun refreshPersonalizedStudyPlan() {
    if (_studyPlanState.value is AsyncState.Loading) return
    viewModelScope.launch {
      _studyPlanState.value = AsyncState.Loading
      val profile = (profileState.value as? UiState.Success)?.data
      val decks = (decksState.value as? UiState.Success)?.data.orEmpty()
      val quizzes = (quizResultsState.value as? UiState.Success)?.data.orEmpty()
      val contextText =
        aiRepository.buildStudentContextSummary(profile, decks, quizzes, subjectSummaries.value)
      val subjects =
        profile?.subjects?.ifEmpty { listOf("General Studies") } ?: listOf("Biology", "Mathematics")

      val result = aiRepository.generatePersonalizedStudyPlan(contextText, subjects)
      result
        .onSuccess { plan -> _studyPlanState.value = AsyncState.Success(plan) }
        .onFailure { err ->
          _studyPlanState.value =
            AsyncState.Error(err.localizedMessage ?: "Failed to generate study plan.")
        }
    }
  }

  // --- FLASHCARDS ---

  fun selectDeck(deckId: String?) {
    _selectedDeckId.value = deckId
  }

  fun createManualDeck(
    title: String,
    subject: String,
    description: String,
    firstFront: String,
    firstBack: String,
    onCreated: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      val initialCards =
        if (firstFront.isNotBlank() && firstBack.isNotBlank()) {
          listOf(GeneratedFlashcardDraft(firstFront, firstBack, ""))
        } else {
          emptyList()
        }
      studyRepository
        .createDeckWithCards(currentUserId, title, subject, description, initialCards)
        .onSuccess { deckId ->
          _snackbarMessage.value = "Created deck \"$title\""
          onCreated(deckId)
        }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create deck" }
    }
  }

  fun generateAiDeck(
    subject: String,
    topic: String,
    cardCount: Int = 6,
    onCreated: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      _isGeneratingDeck.value = true
      try {
        val grade = (profileState.value as? UiState.Success)?.data?.gradeLevel ?: "Class 10"
        val aiResult = aiRepository.generateFlashcards(subject, topic, grade, cardCount)
        aiResult
          .onSuccess { drafts ->
            studyRepository
              .createDeckWithCards(
                userId = currentUserId,
                title = topic.trim().ifBlank { "$subject Deck" },
                subject = subject,
                description = "AI-tailored for $grade ($subject)",
                initialCards = drafts,
              )
              .onSuccess { deckId ->
                _snackbarMessage.value = "Generated ${drafts.size} flashcards for $topic!"
                onCreated(deckId)
              }
              .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save deck." }
          }
          .onFailure { _snackbarMessage.value = it.localizedMessage ?: "AI deck generation failed." }
      } finally {
        _isGeneratingDeck.value = false
      }
    }
  }

  fun addCard(deckId: String, front: String, back: String, hint: String) {
    viewModelScope.launch {
      studyRepository
        .addCardToDeck(currentUserId, deckId, front, back, hint)
        .onSuccess { _snackbarMessage.value = "Flashcard added!" }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not add card." }
    }
  }

  fun gradeCard(deck: FlashcardDeck, card: Flashcard, quality: Int, allCards: List<Flashcard>) {
    viewModelScope.launch {
      studyRepository.recordCardReview(currentUserId, deck, card, quality, allCards).onFailure {
        _snackbarMessage.value = it.localizedMessage ?: "Failed to save card review."
      }
    }
  }

  fun deleteDeck(deckId: String) {
    viewModelScope.launch {
      if (_selectedDeckId.value == deckId) _selectedDeckId.value = null
      studyRepository
        .deleteDeck(currentUserId, deckId)
        .onSuccess { _snackbarMessage.value = "Deck deleted." }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not delete deck." }
    }
  }

  // --- ADAPTIVE QUIZ ENGINE (FIRESTORE QUESTION BANK + LIVE DIFFICULTY) ---

  fun startAiQuiz(
    subject: String,
    topic: String,
    questionCount: Int,
    focusWeakTopics: Boolean,
    replenishWithAi: Boolean = false,
  ) {
    viewModelScope.launch {
      _quizSession.value = AsyncState.Loading
      val cleanSubject = subject.trim().ifBlank { "General" }
      val cleanTopic = topic.trim().ifBlank { "$cleanSubject Core Concepts" }
      val grade = (profileState.value as? UiState.Success)?.data?.gradeLevel ?: "Class 10"
      val subjectSummary =
        subjectSummaries.value.firstOrNull { it.subject.equals(cleanSubject, ignoreCase = true) }
      val weakTopics = if (focusWeakTopics) subjectSummary?.weakTopics.orEmpty() else emptyList()

      val dbQuestionsResult = studyRepository.fetchQuestionBankForSubject(currentUserId, cleanSubject)
      if (dbQuestionsResult.isFailure) {
        _quizSession.value =
          AsyncState.Error(
            dbQuestionsResult.exceptionOrNull()?.localizedMessage
              ?: "Failed to load questions from database."
          )
        return@launch
      }

      val allSubjectDbQuestions = dbQuestionsResult.getOrNull().orEmpty()
      val isGenericTopic =
        cleanTopic.equals("$cleanSubject Core Concepts", ignoreCase = true) ||
          cleanTopic.equals("Mixed Review", ignoreCase = true)
      val topicMatchedDb =
        if (isGenericTopic) {
          allSubjectDbQuestions
        } else {
          allSubjectDbQuestions.filter { q ->
            q.topic.contains(cleanTopic, ignoreCase = true) ||
              q.subtopic.contains(cleanTopic, ignoreCase = true) ||
              q.question.contains(cleanTopic, ignoreCase = true)
          }.ifEmpty { allSubjectDbQuestions }
        }

      var pool = topicMatchedDb
      var sourceLabel = "Firestore Question Bank · Adaptive"

      if (replenishWithAi || pool.size < questionCount) {
        val needed = if (replenishWithAi) questionCount else (questionCount - pool.size).coerceAtLeast(3)
        val generated =
          aiRepository.generateQuiz(cleanSubject, cleanTopic, grade, needed, weakTopics)
        generated.fold(
          onSuccess = { quiz ->
            val saved =
              studyRepository
                .saveQuestionsToBank(currentUserId, cleanSubject, cleanTopic, quiz.questions)
                .getOrNull()
                .orEmpty()
            val merged = (saved + pool).distinctBy { it.id.ifBlank { it.question } }
            pool = merged
            sourceLabel =
              if (topicMatchedDb.isEmpty()) "Saved to Question Bank · Adaptive"
              else "Question Bank + AI Replenished · Adaptive"
          },
          onFailure = { err ->
            if (pool.isEmpty()) {
              _quizSession.value =
                AsyncState.Error(
                  err.localizedMessage ?: "No questions in database and AI generation failed."
                )
              return@launch
            }
          },
        )
      }

      if (pool.isEmpty()) {
        _quizSession.value =
          AsyncState.Error("No questions available for $cleanSubject yet. Add or generate questions to begin.")
        return@launch
      }

      val avgScore = subjectSummary?.averageQuizPercent ?: 70
      val startDifficulty =
        when {
          subjectSummary == null || subjectSummary.quizAttempts == 0 -> 2
          avgScore < 60 -> 1
          avgScore > 82 -> 3
          else -> 2
        }
      val effectiveTargetCount = questionCount.coerceAtMost(pool.size)
      val firstQuestion =
        pickNextAdaptiveQuestion(
          pool = pool,
          alreadyAskedIds = emptySet(),
          targetDifficulty = startDifficulty,
          prioritizeTopics = weakTopics,
        )

      if (firstQuestion == null) {
        _quizSession.value = AsyncState.Error("Unable to select a starting question from the database.")
        return@launch
      }

      _quizSession.value =
        AsyncState.Success(
          ActiveQuizSession(
            title = "$cleanSubject: $cleanTopic",
            subject = cleanSubject,
            topic = cleanTopic,
            sourceLabel = sourceLabel,
            questionPool = pool,
            presentedQuestions = listOf(firstQuestion),
            targetCount = effectiveTargetCount,
            targetDifficulty = startDifficulty,
            focusWeakTopics = focusWeakTopics,
            knownWeakTopics = weakTopics,
          )
        )
    }
  }

  fun selectQuizOption(optionIndex: Int) {
    val current = (_quizSession.value as? AsyncState.Success)?.data ?: return
    if (current.selectedOptionIndex != null || current.isFinished) return
    val question = current.presentedQuestions.getOrNull(current.currentIndex) ?: return
    val isCorrect = optionIndex == question.correctIndex.toInt()
    val updatedMissed =
      if (isCorrect) current.missedSubtopics
      else (current.missedSubtopics + question.subtopic).distinct()
    val nextStreak = if (isCorrect) current.currentStreak + 1 else 0
    val nextDifficulty =
      when {
        isCorrect && nextStreak >= 2 -> (current.targetDifficulty + 1).coerceAtMost(3)
        isCorrect && question.difficulty.toInt() >= current.targetDifficulty ->
          (current.targetDifficulty + 1).coerceAtMost(3)
        !isCorrect -> (current.targetDifficulty - 1).coerceAtLeast(1)
        else -> current.targetDifficulty
      }

    val hasMoreQuestions = current.presentedQuestions.size < current.targetCount
    val adaptationNote =
      when {
        !hasMoreQuestions -> "Final question evaluated — ready to save your mastery progress."
        isCorrect && nextDifficulty > current.targetDifficulty ->
          "Great streak! Stepping up next question to ${difficultyLabel(nextDifficulty)}."
        isCorrect ->
          "Solid answer! Continuing at ${difficultyLabel(nextDifficulty)}."
        else ->
          "Adapting to ${difficultyLabel(nextDifficulty)} to reinforce ${question.subtopic}."
      }

    val updatedQuestion =
      question.copy(
        timesAnswered = question.timesAnswered + 1L,
        timesCorrect = question.timesCorrect + (if (isCorrect) 1L else 0L),
        streak = if (isCorrect) question.streak + 1L else 0L,
        lastAnsweredAtMillis = System.currentTimeMillis(),
      )
    val updatedPresented =
      current.presentedQuestions.toMutableList().apply { set(current.currentIndex, updatedQuestion) }
    val updatedPool =
      current.questionPool.map { if (it.id == updatedQuestion.id) updatedQuestion else it }

    _quizSession.value =
      AsyncState.Success(
        current.copy(
          questionPool = updatedPool,
          presentedQuestions = updatedPresented,
          selectedOptionIndex = optionIndex,
          currentStreak = nextStreak,
          targetDifficulty = nextDifficulty,
          adaptationNote = adaptationNote,
          answeredCorrectly = current.answeredCorrectly + isCorrect,
          missedSubtopics = updatedMissed,
        )
      )

    viewModelScope.launch {
      studyRepository.recordQuestionAttempt(currentUserId, question, isCorrect)
    }
  }

  fun advanceQuiz() {
    val current = (_quizSession.value as? AsyncState.Success)?.data ?: return
    val askedIds = current.presentedQuestions.map { it.id.ifBlank { it.question } }.toSet()
    val canAskAnother = current.presentedQuestions.size < current.targetCount

    val nextQuestion =
      if (canAskAnother) {
        val prioritySubtopics =
          if (current.answeredCorrectly.lastOrNull() == false) {
            (listOfNotNull(current.presentedQuestions.lastOrNull()?.subtopic) +
              current.missedSubtopics +
              current.knownWeakTopics)
              .distinct()
          } else if (current.focusWeakTopics) {
            (current.missedSubtopics + current.knownWeakTopics).distinct()
          } else {
            emptyList()
          }
        pickNextAdaptiveQuestion(
          pool = current.questionPool,
          alreadyAskedIds = askedIds,
          targetDifficulty = current.targetDifficulty,
          prioritizeTopics = prioritySubtopics,
        )
      } else {
        null
      }

    if (nextQuestion == null) {
      val finished = current.copy(isFinished = true)
      _quizSession.value = AsyncState.Success(finished)
      val correctCount = finished.answeredCorrectly.count { it }
      val totalQuestions = finished.presentedQuestions.size.coerceAtLeast(1)
      val duration = ((System.currentTimeMillis() - finished.startedAtMillis) / 1000L).coerceAtLeast(5L)
      viewModelScope.launch {
        studyRepository
          .recordQuizResult(
            userId = currentUserId,
            subject = finished.subject,
            topic = finished.topic,
            quizTitle = finished.title,
            correctCount = correctCount,
            totalQuestions = totalQuestions,
            durationSeconds = duration,
            weakTopics = finished.missedSubtopics,
            studyMode = "quiz",
          )
          .onFailure {
            _snackbarMessage.value = it.localizedMessage ?: "Could not save quiz progress."
          }
      }
    } else {
      _quizSession.value =
        AsyncState.Success(
          current.copy(
            presentedQuestions = current.presentedQuestions + nextQuestion,
            currentIndex = current.currentIndex + 1,
            selectedOptionIndex = null,
            adaptationNote = "",
          )
        )
    }
  }

  fun resetQuizSession() {
    _quizSession.value = AsyncState.Idle
  }

  fun addCustomQuestionToBank(
    subject: String,
    topic: String,
    subtopic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ) {
    viewModelScope.launch {
      studyRepository
        .addCustomQuestionToBank(
          userId = currentUserId,
          subject = subject,
          topic = topic,
          subtopic = subtopic,
          question = question,
          options = options,
          correctIndex = correctIndex,
          explanation = explanation,
          difficulty = difficulty,
        )
        .onSuccess { _snackbarMessage.value = "Question saved to your $subject bank!" }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not save question." }
    }
  }

  fun deleteQuestionFromBank(questionId: String) {
    viewModelScope.launch {
      studyRepository
        .deleteQuestionFromBank(currentUserId, questionId)
        .onSuccess { _snackbarMessage.value = "Removed question from bank." }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not remove question." }
    }
  }

  private fun pickNextAdaptiveQuestion(
    pool: List<QuizBankQuestion>,
    alreadyAskedIds: Set<String>,
    targetDifficulty: Int,
    prioritizeTopics: List<String>,
  ): QuizBankQuestion? {
    val candidates = pool.filter { it.id.ifBlank { it.question } !in alreadyAskedIds }
    if (candidates.isEmpty()) return null

    return candidates.minByOrNull { q ->
      val diffDelta = kotlin.math.abs(q.difficulty.toInt() - targetDifficulty) * 100
      val weakBonus =
        if (prioritizeTopics.any { wt ->
            q.subtopic.contains(wt, ignoreCase = true) || q.topic.contains(wt, ignoreCase = true)
          }
        ) -40
        else 0
      val accuracyRatio =
        if (q.timesAnswered == 0L) 0.45
        else q.timesCorrect.toDouble() / q.timesAnswered.toDouble()
      val masteryPenalty = (accuracyRatio * 50).toInt()
      val recencyPenalty = if (q.timesAnswered == 0L) -25 else 0
      diffDelta + weakBonus + masteryPenalty + recencyPenalty
    }
  }

  private fun difficultyLabel(level: Int): String =
    when (level) {
      1 -> "Level 1 · Foundation"
      3 -> "Level 3 · Challenge"
      else -> "Level 2 · Core"
    }

  // --- AI TUTOR ---

  private var activeTutorJob: Job? = null

  fun askTutor(question: String, subjectOverride: String? = null) {
    val cleanQuestion = question.trim()
    if (cleanQuestion.isBlank() || _streamingTutorText.value != null) return
    lastTutorQuestion = cleanQuestion
    val activeSubject = subjectOverride ?: _tutorSubjectContext.value
    if (subjectOverride != null) {
      _tutorSubjectContext.value = subjectOverride
    }

    activeTutorJob?.cancel()
    activeTutorJob =
      viewModelScope.launch {
        _tutorError.value = null
        _streamingTutorText.value = ""

        val history = (tutorMessagesState.value as? UiState.Success)?.data.orEmpty()
        val profile = (profileState.value as? UiState.Success)?.data
        val decks = (decksState.value as? UiState.Success)?.data.orEmpty()
        val quizzes = (quizResultsState.value as? UiState.Success)?.data.orEmpty()
        val studentContext =
          aiRepository.buildStudentContextSummary(profile, decks, quizzes, subjectSummaries.value)

        studyRepository.saveTutorMessage(currentUserId, "user", cleanQuestion, activeSubject)

        var finalReply = ""
        try {
          aiRepository
            .streamTutorResponse(
              question = cleanQuestion,
              subjectContext = activeSubject,
              studentContext = studentContext,
              history = history,
            )
            .collect { partial ->
              finalReply = partial
              _streamingTutorText.value = partial
            }
          if (finalReply.isNotBlank()) {
            studyRepository.saveTutorMessage(currentUserId, "model", finalReply, activeSubject)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Tutor request failed", e)
          _tutorError.value = e.localizedMessage ?: "AI tutor failed to respond."
        } finally {
          _streamingTutorText.value = null
          activeTutorJob = null
        }
      }
  }

  fun stopTutorResponse() {
    val partial = _streamingTutorText.value?.trim().orEmpty()
    val subject = _tutorSubjectContext.value
    activeTutorJob?.cancel()
    activeTutorJob = null
    _streamingTutorText.value = null
    if (partial.isNotBlank()) {
      viewModelScope.launch {
        studyRepository.saveTutorMessage(currentUserId, "model", partial, subject)
      }
    }
  }

  fun retryLastTutorQuestion() {
    val question =
      lastTutorQuestion
        ?: (tutorMessagesState.value as? UiState.Success)
          ?.data
          ?.lastOrNull { it.role == "user" }
          ?.text
    if (!question.isNullOrBlank()) {
      askTutor(question)
    }
  }

  fun clearTutorChat() {
    activeTutorJob?.cancel()
    activeTutorJob = null
    _streamingTutorText.value = null
    _tutorError.value = null
    viewModelScope.launch {
      studyRepository.clearTutorHistory(currentUserId).onFailure {
        _snackbarMessage.value = it.localizedMessage ?: "Could not clear chat."
      }
    }
  }

  // --- GROUP STUDY SESSIONS ---

  fun openStudySession(sessionId: String?) {
    _activeSessionId.value = sessionId
  }

  fun createStudySession(
    title: String,
    subject: String,
    focusGoal: String,
    timerMinutes: Long,
    sharedDeckTitle: String,
  ) {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      studyRepository
        .createStudySession(name, title, subject, focusGoal, timerMinutes, sharedDeckTitle)
        .onSuccess { code ->
          _activeSessionId.value = code
          _snackbarMessage.value = "Created study room $code!"
        }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not create room." }
    }
  }

  fun joinStudySession(code: String) {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      studyRepository
        .joinStudySessionByCode(code, name)
        .onSuccess { joinedCode ->
          _activeSessionId.value = joinedCode
          _snackbarMessage.value = "Joined room $joinedCode!"
        }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not join room." }
    }
  }

  fun toggleGroupTimer(session: StudySession, start: Boolean) {
    viewModelScope.launch {
      studyRepository.toggleSessionTimer(session, start).onFailure {
        _snackbarMessage.value = it.localizedMessage ?: "Could not update timer."
      }
    }
  }

  fun sendGroupMessage(session: StudySession, text: String, kind: String = "chat") {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      studyRepository.sendGroupMessage(session, name, text, kind).onFailure {
        _snackbarMessage.value = it.localizedMessage ?: "Could not send message."
      }
    }
  }

  fun shareCardInGroup(session: StudySession, front: String, back: String) {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      studyRepository
        .shareCardToSession(session, name, front, back, session.subject)
        .onSuccess { _snackbarMessage.value = "Shared flashcard with group!" }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not share card." }
    }
  }

  fun endGroupSession(sessionId: String) {
    viewModelScope.launch {
      studyRepository
        .endStudySession(sessionId)
        .onSuccess { _snackbarMessage.value = "Study session completed." }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not end session." }
    }
  }

  fun postGroupQuizChallenge(
    session: StudySession,
    topic: String,
    question: String,
    options: List<String>,
    correctIndex: Int,
    explanation: String,
    difficulty: Int,
  ) {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      val draft =
        QuizQuestion(
          question = question,
          options = options,
          correctIndex = correctIndex,
          explanation = explanation,
          subtopic = topic,
          difficulty = difficulty,
        )
      studyRepository
        .postGroupQuizBatch(session, name, topic, listOf(draft))
        .onSuccess { _snackbarMessage.value = "Quiz challenge posted to room!" }
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not post challenge." }
    }
  }

  fun generateAiGroupQuizChallenge(
    session: StudySession,
    topic: String,
    questionCount: Int = 3,
  ) {
    if (_isGeneratingGroupQuiz.value) return
    viewModelScope.launch {
      _isGeneratingGroupQuiz.value = true
      try {
        val profile = (profileState.value as? UiState.Success)?.data
        val grade = profile?.gradeLevel ?: "Class 10"
        val name = profile?.displayName?.ifBlank { null } ?: initialDisplayName
        val cleanTopic = topic.trim().ifBlank { session.focusGoal.ifBlank { session.title } }
        val aiResult =
          aiRepository.generateQuiz(
            subject = session.subject,
            topic = cleanTopic,
            gradeLevel = grade,
            questionCount = questionCount.coerceIn(3, 5),
            weakTopics = emptyList(),
          )
        aiResult
          .onSuccess { generated ->
            studyRepository
              .postGroupQuizBatch(session, name, cleanTopic, generated.questions)
              .onSuccess { count ->
                _snackbarMessage.value = "Added $count AI quiz challenges to the room!"
              }
              .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not save challenge." }
          }
          .onFailure { err ->
            _snackbarMessage.value = err.localizedMessage ?: "AI challenge generation failed."
          }
      } finally {
        _isGeneratingGroupQuiz.value = false
      }
    }
  }

  fun submitGroupQuizAnswer(
    session: StudySession,
    challenge: GroupQuizChallenge,
    selectedIndex: Int,
  ) {
    viewModelScope.launch {
      val name =
        (profileState.value as? UiState.Success)?.data?.displayName?.ifBlank { null }
          ?: initialDisplayName
      studyRepository
        .submitGroupQuizAnswer(session, challenge, name, selectedIndex)
        .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not submit answer." }
    }
  }

  private companion object {
    const val TAG = "StudyViewModel"
    const val STOP_TIMEOUT_MS = 5000L
  }
}
