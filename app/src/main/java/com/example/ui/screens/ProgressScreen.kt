package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.model.FlashcardDeck
import com.example.model.QuizBankQuestion
import com.example.model.QuizResult
import com.example.model.SubjectProgressSummary
import com.example.model.UserProfile
import com.example.ui.components.StudyAnalyticsChartsComponent
import com.example.ui.components.ThemeToggleIconButton
import com.example.ui.state.UiState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(
  profile: UserProfile?,
  decks: List<FlashcardDeck>,
  quizResultsState: UiState<List<QuizResult>>,
  questionBank: List<QuizBankQuestion>,
  subjectSummaries: List<SubjectProgressSummary>,
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  onDrillWeakTopic: (subject: String, topic: String) -> Unit,
  onAskTutorAboutSubject: (subject: String, weakTopics: List<String>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val results = (quizResultsState as? UiState.Success)?.data.orEmpty()
  val avgScore =
    if (results.isEmpty()) 0 else results.map { it.scorePercent.toInt() }.average().toInt()

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("Progress & Mastery", style = MaterialTheme.typography.headlineMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Track your accuracy trends, mastered decks, and weak areas across subjects.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        ThemeToggleIconButton(
          isDarkTheme = isDarkTheme,
          onToggle = onToggleTheme,
        )
      }
    }

    // Aggregate KPI Row
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StatKpiCard(
          label = "Avg Quiz",
          value = "$avgScore%",
          modifier = Modifier.weight(1f),
        )
        StatKpiCard(
          label = "Cards",
          value = "${profile?.totalCardsReviewed ?: 0}",
          modifier = Modifier.weight(1f),
        )
        StatKpiCard(
          label = "Study Min",
          value = "${profile?.totalStudyMinutes ?: 0}",
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Interactive Data Visualization Suite (Quiz Scores, Subject Mastery & Activity/Tier Breakdown)
    item {
      StudyAnalyticsChartsComponent(
        profile = profile,
        decks = decks,
        quizResults = results,
        questionBank = questionBank,
        subjectSummaries = subjectSummaries,
      )
    }

    // Subject Breakdown & Weak Topic Actions
    if (subjectSummaries.isNotEmpty()) {
      item {
        Text("Subject Breakdown", style = MaterialTheme.typography.titleLarge)
      }
      items(subjectSummaries, key = { it.subject }) { summary ->
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(summary.subject, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "${summary.quizAttempts} quizzes · ${summary.averageQuizPercent}% avg",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
            val cardRatio =
              if (summary.totalCards > 0) summary.masteredCards.toFloat() / summary.totalCards
              else 0f
            LinearProgressIndicator(
              progress = { cardRatio.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(
              text = "Flashcards mastered: ${summary.masteredCards} / ${summary.totalCards} (${summary.deckCount} decks)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.weakTopics.isNotEmpty()) {
              Text("Tap a weak topic to drill with a quiz:", style = MaterialTheme.typography.labelMedium)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                summary.weakTopics.forEach { weak ->
                  AssistChip(
                    onClick = { onDrillWeakTopic(summary.subject, weak) },
                    label = { Text(weak) },
                    leadingIcon = {
                      Icon(
                        Icons.Filled.Quiz,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                      )
                    },
                  )
                }
                AssistChip(
                  onClick = { onAskTutorAboutSubject(summary.subject, summary.weakTopics) },
                  label = { Text("Ask AI Tutor") },
                  leadingIcon = {
                    Icon(
                      Icons.Filled.AutoAwesome,
                      contentDescription = null,
                      modifier = Modifier.size(15.dp),
                    )
                  },
                )
              }
            }
          }
        }
      }
    }

    // Recent Quiz History
    when (quizResultsState) {
      UiState.Loading -> {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
      }
      is UiState.Error -> {
        item {
          Text(quizResultsState.message, color = MaterialTheme.colorScheme.error)
        }
      }
      is UiState.Success -> {
        if (results.isNotEmpty()) {
          item {
            Text("Recent Quiz Sessions", style = MaterialTheme.typography.titleLarge)
          }
          items(results.take(15), key = { it.id }) { res ->
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(res.quizTitle, style = MaterialTheme.typography.titleSmall)
                  Text(
                    "${res.subject} · ${res.correctCount}/${res.totalQuestions} correct",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Surface(
                  color =
                    if (res.scorePercent >= 75) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer,
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = "${res.scorePercent}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatKpiCard(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(14.dp).fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineSmall,
        fontFamily = MonoFontFamily,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
