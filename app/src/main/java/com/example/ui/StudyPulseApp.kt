package com.example.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.AppThemeMode
import com.example.core.StreakDateUtils
import com.example.core.signOut
import com.example.data.AiTutorRepository
import com.example.data.StudyRepository
import com.example.model.StudyMode
import com.example.ui.components.AiTutorChatBottomSheet
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FlashcardsScreen
import com.example.ui.screens.GroupStudyScreen
import com.example.ui.screens.PreferencesScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.QuizScreen
import com.example.ui.screens.TutorScreen
import com.example.ui.state.StudyViewModel
import com.example.ui.state.UiState
import com.google.firebase.firestore.FirebaseFirestore

object StudyRoutes {
  const val DASHBOARD = "dashboard"
  const val CARDS = "cards"
  const val QUIZ = "quiz"
  const val GROUPS = "groups"
  const val TUTOR = "tutor"
  const val PROGRESS = "progress"
  const val PREFERENCES = "preferences"
}

private data class NavTab(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val NAV_TABS =
  listOf(
    NavTab(StudyRoutes.DASHBOARD, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    NavTab(StudyRoutes.CARDS, R.string.nav_cards, Icons.Filled.Style, Icons.Outlined.Style),
    NavTab(StudyRoutes.QUIZ, R.string.nav_quiz, Icons.Filled.Quiz, Icons.Outlined.Quiz),
    NavTab(StudyRoutes.GROUPS, R.string.nav_groups, Icons.Filled.Groups, Icons.Outlined.Groups),
    NavTab(StudyRoutes.TUTOR, R.string.nav_tutor, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(StudyRoutes.PROGRESS, R.string.nav_progress, Icons.Filled.BarChart, Icons.Outlined.BarChart),
  )

@Composable
fun StudyPulseMain(
  currentUserId: String,
  defaultDisplayName: String,
  themeMode: AppThemeMode,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onSelectThemeMode: (AppThemeMode) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val viewModel: StudyViewModel =
    viewModel(
      key = currentUserId,
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val dbId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            StudyViewModel(
              studyRepository = StudyRepository(db),
              aiRepository = AiTutorRepository(),
              currentUserId = currentUserId,
              initialDisplayName = defaultDisplayName,
            )
          }
        },
    )

  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val decksState by viewModel.decksState.collectAsStateWithLifecycle()
  val selectedDeckId by viewModel.selectedDeckId.collectAsStateWithLifecycle()
  val selectedDeckCardsState by viewModel.selectedDeckCardsState.collectAsStateWithLifecycle()
  val isGeneratingDeck by viewModel.isGeneratingDeck.collectAsStateWithLifecycle()
  val quizResultsState by viewModel.quizResultsState.collectAsStateWithLifecycle()
  val questionBankState by viewModel.questionBankState.collectAsStateWithLifecycle()
  val subjectSummaries by viewModel.subjectSummaries.collectAsStateWithLifecycle()
  val studyPlanState by viewModel.studyPlanState.collectAsStateWithLifecycle()
  val quizSessionState by viewModel.quizSession.collectAsStateWithLifecycle()
  val tutorMessagesState by viewModel.tutorMessagesState.collectAsStateWithLifecycle()
  val streamingTutorText by viewModel.streamingTutorText.collectAsStateWithLifecycle()
  val tutorError by viewModel.tutorError.collectAsStateWithLifecycle()
  val tutorSubjectContext by viewModel.tutorSubjectContext.collectAsStateWithLifecycle()
  val studySessionsState by viewModel.studySessionsState.collectAsStateWithLifecycle()
  val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
  val activeGroupSessionState by viewModel.activeGroupSessionState.collectAsStateWithLifecycle()
  val groupMessagesState by viewModel.groupMessagesState.collectAsStateWithLifecycle()
  val sharedCardsState by viewModel.sharedCardsState.collectAsStateWithLifecycle()
  val groupQuizChallengesState by viewModel.groupQuizChallengesState.collectAsStateWithLifecycle()
  val groupQuizResponsesState by viewModel.groupQuizResponsesState.collectAsStateWithLifecycle()
  val isGeneratingGroupQuiz by viewModel.isGeneratingGroupQuiz.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
  val subjectStreaksState by viewModel.subjectStreaksState.collectAsStateWithLifecycle()
  val availableDashboardSubjects by viewModel.availableDashboardSubjects.collectAsStateWithLifecycle()
  val selectedDashboardSubject by viewModel.selectedDashboardSubject.collectAsStateWithLifecycle()
  val filteredLiveStreak by viewModel.filteredLiveStreak.collectAsStateWithLifecycle()
  val isLoggingStreakPulse by viewModel.isLoggingStreakPulse.collectAsStateWithLifecycle()
  val reviewSchedulesState by viewModel.reviewSchedulesState.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearSnackbar()
    }
  }

  val profile = (profileState as? UiState.Success)?.data
  val needsOnboarding = profileState is UiState.Success && profile == null

  var preselectedQuizSubject by remember { mutableStateOf<String?>(null) }
  var preselectedQuizTopic by remember { mutableStateOf<String?>(null) }
  var showTutorSheet by remember { mutableStateOf(false) }
  var tutorSheetDraft by remember { mutableStateOf("") }

  if (needsOnboarding) {
    PreferencesScreen(
      existingProfile = null,
      defaultName = defaultDisplayName,
      isMandatoryOnboarding = true,
      isSaving = isSavingProfile,
      themeMode = themeMode,
      isDarkTheme = isDarkTheme,
      onSelectThemeMode = onSelectThemeMode,
      snackbarMessage = snackbarMessage,
      onClearSnackbar = { viewModel.clearSnackbar() },
      onBack = null,
      onSave = { name, grade, subjects, mode, dailyGoal ->
        viewModel.saveProfile(
          displayName = name,
          gradeLevel = grade,
          subjects = subjects,
          preferredStudyMode = mode,
          dailyGoalMinutes = dailyGoal,
          isNewProfile = true,
        )
      },
    )
    return
  }

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: StudyRoutes.DASHBOARD
  val showBottomOrRailNav = currentRoute != StudyRoutes.PREFERENCES

  fun navigateToTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = MaterialTheme.colorScheme.background,
      bottomBar = {
        if (!useNavigationRail && showBottomOrRailNav) {
          NavigationBar {
            NAV_TABS.forEach { tab ->
              val selected = currentRoute == tab.route
              val label = stringResource(tab.labelRes)
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label, maxLines = 1) },
                modifier = Modifier.testTag("nav_${tab.route}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavigationRail && showBottomOrRailNav) {
          NavigationRail {
            NAV_TABS.forEach { tab ->
              val selected = currentRoute == tab.route
              val label = stringResource(tab.labelRes)
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("nav_${tab.route}"),
              )
            }
            Spacer(modifier = Modifier.weight(1f))
            ThemeToggleIconButton(
              isDarkTheme = isDarkTheme,
              onToggle = onToggleTheme,
              modifier = Modifier.padding(bottom = 12.dp),
              testTag = "rail_theme_toggle_button",
            )
          }
        }

        NavHost(
          navController = navController,
          startDestination = StudyRoutes.DASHBOARD,
          modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
          composable(StudyRoutes.DASHBOARD) {
            DashboardScreen(
              profile = profile,
              decks = (decksState as? UiState.Success)?.data.orEmpty(),
              quizResults = (quizResultsState as? UiState.Success)?.data.orEmpty(),
              subjectSummaries = subjectSummaries,
              studyPlanState = studyPlanState,
              subjectStreaks = (subjectStreaksState as? UiState.Success)?.data.orEmpty(),
              availableSubjects = availableDashboardSubjects,
              selectedSubject = selectedDashboardSubject,
              onSelectSubject = { viewModel.selectDashboardSubject(it) },
              liveStreak = filteredLiveStreak,
              isLoggingStreakPulse = isLoggingStreakPulse,
              onLogDailyStudyPulse = {
                viewModel.logDailyStudyPulse(subject = selectedDashboardSubject)
              },
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onEditProfile = {
                navController.navigate(StudyRoutes.PREFERENCES) { launchSingleTop = true }
              },
              onSignOut = { signOut(credentialManager, scope) },
              onSelectStudyMode = { mode -> viewModel.selectStudyMode(mode) },
              onRefreshStudyPlan = { viewModel.refreshPersonalizedStudyPlan() },
              onLaunchRecommendation = { rec ->
                val mode = StudyMode.fromKey(rec.modeKey)
                viewModel.selectStudyMode(mode)
                when (mode) {
                  StudyMode.SPACED_REPETITION -> navigateToTab(StudyRoutes.CARDS)
                  StudyMode.QUIZ_DRILL -> {
                    preselectedQuizSubject = rec.subjectFocus
                    preselectedQuizTopic = rec.title
                    navigateToTab(StudyRoutes.QUIZ)
                  }
                  StudyMode.ACTIVE_RECALL,
                  StudyMode.MIXED -> {
                    viewModel.askTutor(
                      "Guide me through a ${rec.actionMinutes}-minute ${rec.title} session on ${rec.subjectFocus}.",
                      rec.subjectFocus,
                    )
                    navigateToTab(StudyRoutes.TUTOR)
                  }
                }
              },
              onStartSubjectQuiz = { subj ->
                preselectedQuizSubject =
                  if (StreakDateUtils.isConcreteSubject(subj)) subj else null
                preselectedQuizTopic = null
                viewModel.resetQuizSession()
                navigateToTab(StudyRoutes.QUIZ)
              },
              onDrillWeakTopic = { subj, topic ->
                preselectedQuizSubject = subj
                preselectedQuizTopic = topic
                viewModel.resetQuizSession()
                navigateToTab(StudyRoutes.QUIZ)
              },
              onNavigateCards = { navigateToTab(StudyRoutes.CARDS) },
              onNavigateQuiz = { navigateToTab(StudyRoutes.QUIZ) },
              onNavigateGroups = { navigateToTab(StudyRoutes.GROUPS) },
              onNavigateTutor = { navigateToTab(StudyRoutes.TUTOR) },
              onNavigateProgress = { navigateToTab(StudyRoutes.PROGRESS) },
            )
          }

          composable(StudyRoutes.CARDS) {
            FlashcardsScreen(
              subjects = profile?.subjects.orEmpty(),
              decksState = decksState,
              selectedDeckId = selectedDeckId,
              selectedDeckCardsState = selectedDeckCardsState,
              reviewSchedules = (reviewSchedulesState as? UiState.Success)?.data.orEmpty(),
              isGeneratingDeck = isGeneratingDeck,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onSelectDeck = { viewModel.selectDeck(it) },
              onCreateManualDeck = { title, subj, desc, front, back ->
                viewModel.createManualDeck(title, subj, desc, front, back)
              },
              onGenerateAiDeck = { subj, topic, count ->
                viewModel.generateAiDeck(subj, topic, count)
              },
              onAddCard = { deckId, front, back, hint ->
                viewModel.addCard(deckId, front, back, hint)
              },
              onGradeCard = { deck, card, quality, allCards ->
                viewModel.gradeCard(deck, card, quality, allCards)
              },
              onDeleteDeck = { viewModel.deleteDeck(it) },
              onAskTutorAboutCard = { subj, front, back ->
                viewModel.setTutorSubjectContext(subj)
                tutorSheetDraft =
                  "Help me understand this $subj flashcard: \"$front\" (Answer: \"$back\"). Give me a clear explanation and memory tip."
                showTutorSheet = true
              },
            )
          }

          composable(StudyRoutes.QUIZ) {
            QuizScreen(
              subjects = profile?.subjects.orEmpty(),
              subjectSummaries = subjectSummaries,
              questionBankState = questionBankState,
              quizSessionState = quizSessionState,
              preselectedSubject = preselectedQuizSubject,
              preselectedTopic = preselectedQuizTopic,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onStartQuiz = { subj, topic, count, focusWeak, replenish ->
                viewModel.startAiQuiz(subj, topic, count, focusWeak, replenish)
              },
              onAddCustomQuestion = { subj, topic, sub, q, opts, correctIdx, exp, diff ->
                viewModel.addCustomQuestionToBank(subj, topic, sub, q, opts, correctIdx, exp, diff)
              },
              onSelectOption = { viewModel.selectQuizOption(it) },
              onAdvanceQuiz = { viewModel.advanceQuiz() },
              onResetQuiz = { viewModel.resetQuizSession() },
              onAskTutorAboutQuestion = { question, selectedIdx ->
                val chosenOption = question.options.getOrNull(selectedIdx) ?: ""
                val rightOption = question.options.getOrNull(question.correctIndex.toInt()) ?: ""
                viewModel.setTutorSubjectContext(question.subject)
                tutorSheetDraft =
                  "I just answered this ${question.subject} question: \"${question.question}\". I picked \"$chosenOption\" and the correct answer is \"$rightOption\". Can you walk me through why?"
                showTutorSheet = true
              },
              onAskTutorAboutWeakTopics = { subj, weakTopics ->
                val listText = weakTopics.joinToString(", ")
                viewModel.askTutor(
                  "I just finished a $subj quiz and struggled with: $listText. Explain these clearly and give me a memory tip.",
                  subj,
                )
                navigateToTab(StudyRoutes.TUTOR)
              },
            )
          }

          composable(StudyRoutes.GROUPS) {
            GroupStudyScreen(
              currentUserId = currentUserId,
              subjects = profile?.subjects.orEmpty(),
              sessionsState = studySessionsState,
              activeSessionId = activeSessionId,
              activeSessionState = activeGroupSessionState,
              groupMessagesState = groupMessagesState,
              sharedCardsState = sharedCardsState,
              groupQuizChallengesState = groupQuizChallengesState,
              groupQuizResponsesState = groupQuizResponsesState,
              isGeneratingGroupQuiz = isGeneratingGroupQuiz,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onOpenSession = { viewModel.openStudySession(it) },
              onCreateSession = { title, subj, goal, mins, deck ->
                viewModel.createStudySession(title, subj, goal, mins, deck)
              },
              onJoinSession = { viewModel.joinStudySession(it) },
              onToggleTimer = { session, start -> viewModel.toggleGroupTimer(session, start) },
              onSendMessage = { session, text, kind -> viewModel.sendGroupMessage(session, text, kind) },
              onShareCard = { session, front, back -> viewModel.shareCardInGroup(session, front, back) },
              onGenerateAiChallenge = { session, topic ->
                viewModel.generateAiGroupQuizChallenge(session, topic)
              },
              onPostManualChallenge = { session, topic, q, opts, correctIdx, exp, diff ->
                viewModel.postGroupQuizChallenge(session, topic, q, opts, correctIdx, exp, diff)
              },
              onSubmitChallengeAnswer = { session, challenge, idx ->
                viewModel.submitGroupQuizAnswer(session, challenge, idx)
              },
              onEndSession = { viewModel.endGroupSession(it) },
            )
          }

          composable(StudyRoutes.TUTOR) {
            TutorScreen(
              profile = profile,
              subjectContext = tutorSubjectContext,
              messagesState = tutorMessagesState,
              streamingText = streamingTutorText,
              tutorError = tutorError,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onSelectSubjectContext = { viewModel.setTutorSubjectContext(it) },
              onSendQuestion = { viewModel.askTutor(it) },
              onStopStreaming = { viewModel.stopTutorResponse() },
              onClearError = { viewModel.clearTutorError() },
              onRetryLastQuestion = { viewModel.retryLastTutorQuestion() },
              onClearChat = { viewModel.clearTutorChat() },
            )
          }

          composable(StudyRoutes.PROGRESS) {
            ProgressScreen(
              profile = profile,
              decks = (decksState as? UiState.Success)?.data.orEmpty(),
              quizResultsState = quizResultsState,
              questionBank = (questionBankState as? UiState.Success)?.data.orEmpty(),
              subjectSummaries = subjectSummaries,
              isDarkTheme = isDarkTheme,
              onToggleTheme = onToggleTheme,
              onDrillWeakTopic = { subj, topic ->
                preselectedQuizSubject = subj
                preselectedQuizTopic = topic
                viewModel.resetQuizSession()
                navigateToTab(StudyRoutes.QUIZ)
              },
                onAskTutorAboutSubject = { subj, weakTopics ->
                  val topicsStr = weakTopics.joinToString(", ")
                  viewModel.askTutor(
                    "Based on my $subj progress, help me master these weak topics: $topicsStr.",
                    subj,
                  )
                  navigateToTab(StudyRoutes.TUTOR)
                },
              )
            }

            composable(StudyRoutes.PREFERENCES) {
              PreferencesScreen(
                existingProfile = profile,
                defaultName = defaultDisplayName,
                isMandatoryOnboarding = false,
                isSaving = isSavingProfile,
                themeMode = themeMode,
                isDarkTheme = isDarkTheme,
                onSelectThemeMode = onSelectThemeMode,
                onBack = { navController.popBackStack() },
                onSave = { name, grade, subjects, mode, dailyGoal ->
                  viewModel.saveProfile(
                    displayName = name,
                    gradeLevel = grade,
                    subjects = subjects,
                    preferredStudyMode = mode,
                    dailyGoalMinutes = dailyGoal,
                    isNewProfile = profile == null,
                    onDone = { navController.popBackStack() },
                  )
                },
              )
            }
          }
        }
      }
    }

  AiTutorChatBottomSheet(
    visible = showTutorSheet,
    profile = profile,
    subjectContext = tutorSubjectContext,
    messagesState = tutorMessagesState,
    streamingText = streamingTutorText,
    tutorError = tutorError,
    initialDraft = tutorSheetDraft,
    onSelectSubjectContext = { viewModel.setTutorSubjectContext(it) },
    onSendQuestion = { question ->
      tutorSheetDraft = ""
      viewModel.askTutor(question)
    },
    onStopStreaming = { viewModel.stopTutorResponse() },
    onClearError = { viewModel.clearTutorError() },
    onRetryLastQuestion = { viewModel.retryLastTutorQuestion() },
    onClearChat = { viewModel.clearTutorChat() },
    onDismiss = { showTutorSheet = false },
  )
}
