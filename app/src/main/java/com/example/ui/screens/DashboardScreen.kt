package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.LiveStreakSnapshot
import com.example.core.StreakDateUtils
import com.example.model.FlashcardDeck
import com.example.model.PersonalizedStudyPlan
import com.example.model.QuizResult
import com.example.model.StudyMode
import com.example.model.StudyRecommendation
import com.example.model.SubjectProgressSummary
import com.example.model.SubjectStreak
import com.example.model.UserProfile
import com.example.ui.components.DashboardProgressAnalyticsCard
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.components.VisualStreakCounterCard
import com.example.ui.state.AsyncState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  profile: UserProfile?,
  decks: List<FlashcardDeck>,
  quizResults: List<QuizResult>,
  subjectSummaries: List<SubjectProgressSummary>,
  studyPlanState: AsyncState<PersonalizedStudyPlan>,
  subjectStreaks: List<SubjectStreak> = emptyList(),
  availableSubjects: List<String> = listOf(StreakDateUtils.ALL_SUBJECTS_FILTER),
  selectedSubject: String = StreakDateUtils.ALL_SUBJECTS_FILTER,
  onSelectSubject: (String) -> Unit = {},
  liveStreak: LiveStreakSnapshot =
    StreakDateUtils.buildLiveSnapshot(
      rawStreakDays = profile?.streakDays ?: 0L,
      rawLongestStreakDays = profile?.longestStreakDays ?: (profile?.streakDays ?: 0L),
      lastStudyEpochDay = profile?.lastStudyEpochDay ?: 0L,
      rawTodayMinutes = profile?.todayStudyMinutes ?: 0L,
      dailyGoalMinutes = profile?.dailyGoalMinutes ?: 30L,
      recentStudyEpochDays = profile?.recentStudyEpochDays.orEmpty(),
    ),
  isLoggingStreakPulse: Boolean = false,
  onLogDailyStudyPulse: () -> Unit = {},
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onEditProfile: () -> Unit,
  onSignOut: () -> Unit,
  onSelectStudyMode: (StudyMode) -> Unit,
  onRefreshStudyPlan: () -> Unit,
  onLaunchRecommendation: (StudyRecommendation) -> Unit,
  onStartSubjectQuiz: (String) -> Unit = { _ -> },
  onDrillWeakTopic: (String, String) -> Unit = { _, _ -> },
  onNavigateCards: () -> Unit,
  onNavigateQuiz: () -> Unit,
  onNavigateGroups: () -> Unit,
  onNavigateTutor: () -> Unit,
  onNavigateProgress: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedMode = StudyMode.fromKey(profile?.preferredStudyMode)
  val isFiltered = StreakDateUtils.isConcreteSubject(selectedSubject)

  val filteredDecks =
    remember(decks, selectedSubject, isFiltered) {
      if (!isFiltered) decks
      else decks.filter { it.subject.equals(selectedSubject, ignoreCase = true) }
    }
  val filteredQuizzes =
    remember(quizResults, selectedSubject, isFiltered) {
      if (!isFiltered) quizResults
      else quizResults.filter { it.subject.equals(selectedSubject, ignoreCase = true) }
    }
  val filteredSummaries =
    remember(subjectSummaries, selectedSubject, isFiltered) {
      if (!isFiltered) subjectSummaries
      else subjectSummaries.filter { it.subject.equals(selectedSubject, ignoreCase = true) }
    }
  val subjectStreakDaysByKey =
    remember(subjectStreaks) {
      subjectStreaks.associate { s ->
        StreakDateUtils.subjectDocKey(s.subject.ifBlank { s.id }) to s.streakDays.toInt()
      }
    }

  val totalCards = filteredDecks.sumOf { it.cardCount.toInt() }
  val masteredCards = filteredDecks.sumOf { it.masteredCount.toInt() }
  val dailyGoal = (liveStreak.dailyGoalMinutes).coerceAtLeast(1)
  val goalRatio = (liveStreak.todayStudyMinutes.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    // Top App Greeting Row
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Surface(
            onClick = onEditProfile,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.testTag("dashboard_grade_badge"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.School,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = profile?.gradeLevel ?: "Select Class 1–12",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }
          Text(
            text = "Hello, ${profile?.displayName?.split(" ")?.firstOrNull() ?: "Scholar"}",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ThemeToggleIconButton(
            isDarkTheme = isDarkTheme,
            onToggle = onToggleTheme,
          )
          IconButton(
            onClick = onEditProfile,
            modifier = Modifier.testTag("edit_profile_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Tune,
              contentDescription = stringResource(R.string.cd_edit_profile),
            )
          }
          IconButton(
            onClick = onSignOut,
            modifier = Modifier.testTag("sign_out_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Logout,
              contentDescription = stringResource(R.string.cd_sign_out),
            )
          }
        }
      }
    }

    // Subject Filter Strip (controls both Streak View and Progress Analytics)
    if (availableSubjects.size > 1) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.FilterList,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.dashboard_filter_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (isFiltered) {
              Text(
                text = selectedSubject,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          LazyRow(
            modifier = Modifier.fillMaxWidth().testTag("dashboard_subject_filter_strip"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(availableSubjects, key = { it }) { subject ->
              val selected = selectedSubject.equals(subject, ignoreCase = true)
              val chipKey =
                if (subject == StreakDateUtils.ALL_SUBJECTS_FILTER) "all_subjects"
                else StreakDateUtils.subjectDocKey(subject)
              FilterChip(
                selected = selected,
                onClick = { onSelectSubject(subject) },
                label = { Text(subject, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  ),
                modifier = Modifier.testTag("subject_filter_chip_$chipKey"),
              )
            }
          }
        }
      }
    }

    // Real-Time Visual Streak Counter Card (scoped to active subject filter)
    item {
      VisualStreakCounterCard(
        streak = liveStreak,
        isLoggingPulse = isLoggingStreakPulse,
        onLogDailyStudyPulse = onLogDailyStudyPulse,
        onQuickReviewCards = onNavigateCards,
      )
    }

    // Hero Pulse Card with Artwork & Progress Ring
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box {
          Image(
            painter = painterResource(id = R.drawable.img_study_hero),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            alpha = 0.24f,
            modifier = Modifier.matchParentSize(),
          )
          Box(
            modifier =
              Modifier.matchParentSize()
                .background(
                  Brush.horizontalGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                    )
                  )
                )
          )
          Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            StudyProgressRing(
              progress = goalRatio,
              centerLabel = "${(goalRatio * 100).toInt()}%",
              ringColor = MaterialTheme.colorScheme.secondaryContainer,
              trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.LocalFireDepartment,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.tertiaryContainer,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text =
                    when {
                      isFiltered && liveStreak.currentStreakDays > 0 ->
                        "${liveStreak.currentStreakDays}-day $selectedSubject streak · Best ${liveStreak.longestStreakDays}d"
                      isFiltered -> "Start $selectedSubject Day 1 streak"
                      liveStreak.currentStreakDays > 0 ->
                        "${liveStreak.currentStreakDays}-day streak · Best ${liveStreak.longestStreakDays}d"
                      else -> "Ready to ignite Day 1"
                    },
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text =
                  if (isFiltered)
                    "$selectedSubject · ${filteredDecks.size} decks · ${filteredQuizzes.size} quizzes"
                  else "${profile?.totalCardsReviewed ?: 0} cards · ${quizResults.size} quizzes",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Mastery: $masteredCards / $totalCards cards · Today ${liveStreak.todayStudyMinutes}/${dailyGoal}m",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        }
      }
    }

    // Filtered Study Progress Analytics Card
    item {
      DashboardProgressAnalyticsCard(
        selectedSubject = selectedSubject,
        filteredDecks = filteredDecks,
        filteredQuizzes = filteredQuizzes,
        onOpenFullAnalytics = onNavigateProgress,
        onStartSubjectQuiz = { subj ->
          if (StreakDateUtils.isConcreteSubject(subj)) onStartSubjectQuiz(subj) else onNavigateQuiz()
        },
        onDrillWeakTopic = onDrillWeakTopic,
      )
    }

    // Choose How To Study Effectively + AI Personalized Plan
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
              Text(
                text = "Choose How You Study",
                style = MaterialTheme.typography.titleLarge,
              )
            }
            IconButton(
              onClick = onRefreshStudyPlan,
              modifier = Modifier.testTag("refresh_study_plan_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh AI study recommendations",
              )
            }
          }

          Text(
            text = "Pick your preferred study method or let Gemini adapt a session using your ${profile?.gradeLevel ?: "class"} progress.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            StudyMode.entries.forEach { mode ->
              FilterChip(
                selected = selectedMode == mode,
                onClick = { onSelectStudyMode(mode) },
                label = { Text(mode.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                  ),
              )
            }
          }

          when (studyPlanState) {
            AsyncState.Idle -> {
              OutlinedButton(
                onClick = onRefreshStudyPlan,
                modifier = Modifier.fillMaxWidth().testTag("generate_study_plan_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Analyze My Progress & Recommend Study Plan")
              }
            }
            AsyncState.Loading -> {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                  "Tailoring study strategies to your subjects & weak topics...",
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
            is AsyncState.Error -> {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = studyPlanState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                  )
                  OutlinedButton(onClick = onRefreshStudyPlan) { Text("Retry") }
                }
              }
            }
            is AsyncState.Success -> {
              val plan = studyPlanState.data
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "AI Coach · Focus on ${plan.focusSubject}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                  Text(
                    text = plan.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }

              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.recommendations.forEach { rec ->
                  RecommendationActionCard(
                    recommendation = rec,
                    onClick = { onLaunchRecommendation(rec) },
                  )
                }
              }
            }
          }
        }
      }
    }

    // Quick Studio Actions Grid
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "Study Studio",
          style = MaterialTheme.typography.titleLarge,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          QuickStudioTile(
            title = "Flashcards",
            subtitle = "${decks.size} decks",
            icon = Icons.Filled.Style,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            onClick = onNavigateCards,
            modifier = Modifier.weight(1f).testTag("tile_flashcards"),
          )
          QuickStudioTile(
            title = "Adaptive Quiz",
            subtitle = "AI & weak topics",
            icon = Icons.Filled.Quiz,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            onClick = onNavigateQuiz,
            modifier = Modifier.weight(1f).testTag("tile_quiz"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          QuickStudioTile(
            title = "Group Rooms",
            subtitle = "Live study & timer",
            icon = Icons.Filled.Groups,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            onClick = onNavigateGroups,
            modifier = Modifier.weight(1f).testTag("tile_groups"),
          )
          QuickStudioTile(
            title = "Progress & Analytics",
            subtitle = "Trends & mastery",
            icon = Icons.Filled.BarChart,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            onClick = onNavigateProgress,
            modifier = Modifier.weight(1f).testTag("tile_progress"),
          )
        }
      }
    }

    // Subject Mastery Overview
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Your Subjects", style = MaterialTheme.typography.titleLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
              onClick = onEditProfile,
              label = { Text(stringResource(R.string.preferences_edit_subjects)) },
              leadingIcon = {
                Icon(
                  Icons.Filled.Tune,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              modifier = Modifier.testTag("dashboard_edit_subjects_chip"),
            )
            AssistChip(
              onClick = onNavigateTutor,
              label = { Text("Ask AI Tutor") },
              leadingIcon = {
                Icon(
                  Icons.Filled.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
            )
          }
        }
        if (filteredSummaries.isEmpty()) {
          Text(
            text =
              if (isFiltered)
                "No decks or quizzes logged for $selectedSubject yet. Check in above or start a $selectedSubject quiz!"
              else "Add subjects in your profile to track mastery across your classes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          filteredSummaries.forEach { summary ->
            val masteryRatio =
              if (summary.totalCards > 0) summary.masteredCards.toFloat() / summary.totalCards
              else (summary.averageQuizPercent / 100f)
            val subjStreakDays =
              subjectStreakDaysByKey[StreakDateUtils.subjectDocKey(summary.subject)] ?: 0
            val cardIsSelected =
              isFiltered && summary.subject.equals(selectedSubject, ignoreCase = true)
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border =
                if (cardIsSelected)
                  BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else null,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.medium)
                  .clickable {
                    onSelectSubject(
                      if (cardIsSelected) StreakDateUtils.ALL_SUBJECTS_FILTER else summary.subject
                    )
                  }
                  .testTag("subject_summary_card_${StreakDateUtils.subjectDocKey(summary.subject)}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(
                      text = summary.subject,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (subjStreakDays > 0) {
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                      ) {
                        Text(
                          text = "${subjStreakDays}d",
                          style = MaterialTheme.typography.labelSmall,
                          fontFamily = MonoFontFamily,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onTertiaryContainer,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Text(
                    text =
                      if (summary.quizAttempts > 0) "Avg Quiz ${summary.averageQuizPercent}%"
                      else "${summary.masteredCards}/${summary.totalCards} cards",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.secondary,
                  )
                }
                LinearProgressIndicator(
                  progress = { masteryRatio.coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                  color = MaterialTheme.colorScheme.secondary,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudyProgressRing(
  progress: Float,
  centerLabel: String,
  ringColor: Color,
  trackColor: Color,
) {
  val animatedSweep by animateFloatAsState(
    targetValue = 360f * progress.coerceIn(0.05f, 1f),
    animationSpec = spring(stiffness = 300f),
    label = "hero_ring_sweep",
  )
  Box(
    modifier = Modifier.size(84.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokeWidth = 9.dp.toPx()
      drawArc(
        color = trackColor,
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
      drawArc(
        color = ringColor,
        startAngle = -90f,
        sweepAngle = animatedSweep,
        useCenter = false,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
    }
    Text(
      text = centerLabel,
      style = MaterialTheme.typography.titleMedium,
      fontFamily = MonoFontFamily,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onPrimary,
    )
  }
}

@Composable
private fun RecommendationActionCard(
  recommendation: StudyRecommendation,
  onClick: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "${recommendation.actionMinutes}m",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = "${recommendation.title} · ${recommendation.subjectFocus}",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = recommendation.reason,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = "Launch study activity",
        tint = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@Composable
private fun QuickStudioTile(
  title: String,
  subtitle: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = containerColor),
    modifier = modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(26.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = contentColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = contentColor.copy(alpha = 0.82f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
