package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.StreakDateUtils
import com.example.model.FlashcardDeck
import com.example.model.QuizResult
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardProgressAnalyticsCard(
  selectedSubject: String,
  filteredDecks: List<FlashcardDeck>,
  filteredQuizzes: List<QuizResult>,
  onOpenFullAnalytics: () -> Unit,
  onStartSubjectQuiz: (String) -> Unit,
  onDrillWeakTopic: (subject: String, topic: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isFiltered = StreakDateUtils.isConcreteSubject(selectedSubject)
  val totalCards = filteredDecks.sumOf { it.cardCount.toInt() }
  val masteredCards = filteredDecks.sumOf { it.masteredCount.toInt() }
  val avgScore =
    if (filteredQuizzes.isEmpty()) null
    else filteredQuizzes.map { it.scorePercent.toInt() }.average().toInt()
  val weakTopics =
    filteredQuizzes
      .flatMap { q -> q.weakTopics.map { it to q.subject } }
      .groupingBy { it.first }
      .eachCount()
      .entries
      .sortedByDescending { it.value }
      .map { it.key }
      .take(4)

  val recentChartPoints = filteredQuizzes.take(6).reversed()

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier.fillMaxWidth().testTag("dashboard_analytics_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header + Full Analytics CTA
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
          Icon(
            imageVector = Icons.Filled.Analytics,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = stringResource(R.string.dashboard_analytics_title),
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (isFiltered) "Scoped to $selectedSubject"
                else "Across all subjects",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        TextButton(
          onClick = onOpenFullAnalytics,
          modifier = Modifier.testTag("dashboard_open_full_analytics_button"),
        ) {
          Text(stringResource(R.string.dashboard_open_full_analytics))
          Spacer(modifier = Modifier.width(4.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      // 3 Filtered KPIs
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AnalyticsKpiTile(
          label = "Avg Quiz",
          value = avgScore?.let { "$it%" } ?: "--",
          highlight = (avgScore ?: 0) >= 75,
          modifier = Modifier.weight(1f).testTag("analytics_kpi_avg_quiz"),
        )
        AnalyticsKpiTile(
          label = "Mastered",
          value = "$masteredCards/$totalCards",
          highlight = totalCards > 0 && masteredCards == totalCards,
          modifier = Modifier.weight(1f).testTag("analytics_kpi_mastered"),
        )
        AnalyticsKpiTile(
          label = "Quizzes",
          value = "${filteredQuizzes.size}",
          highlight = filteredQuizzes.isNotEmpty(),
          modifier = Modifier.weight(1f).testTag("analytics_kpi_quizzes"),
        )
      }

      // Recent Quiz Score Trend Mini-Chart
      if (recentChartPoints.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text =
              if (isFiltered) "Recent $selectedSubject Quiz Scores"
              else "Recent Quiz Score Trend",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          RecentScoreTrendBars(
            quizzes = recentChartPoints,
            modifier = Modifier.fillMaxWidth().testTag("analytics_quiz_trend_chart"),
          )
        }
      } else {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(
              modifier = Modifier.weight(1f).padding(end = 10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text =
                  if (isFiltered) "No $selectedSubject quizzes yet"
                  else "No quiz trends yet",
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text =
                  if (isFiltered)
                    "Take a quick $selectedSubject quiz to unlock score trends & weak-topic coaching."
                  else "Complete a quiz to visualize your accuracy trend here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            OutlinedButton(
              onClick = { onStartSubjectQuiz(selectedSubject) },
              modifier = Modifier.testTag("analytics_empty_start_quiz_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Quiz,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Quiz")
            }
          }
        }
      }

      // Weak Topic Focus Chips
      if (weakTopics.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Focus Topics (tap to drill)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            weakTopics.forEach { topic ->
              val drillSubject =
                if (isFiltered) selectedSubject
                else filteredQuizzes.firstOrNull { topic in it.weakTopics }?.subject ?: "General"
              AssistChip(
                onClick = { onDrillWeakTopic(drillSubject, topic) },
                label = { Text(topic, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Filled.TrackChanges,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(15.dp),
                  )
                },
                modifier = Modifier.testTag("analytics_weak_topic_chip"),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AnalyticsKpiTile(
  label: String,
  value: String,
  highlight: Boolean,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color =
      if (highlight) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Bold,
        color =
          if (highlight) MaterialTheme.colorScheme.onSecondaryContainer
          else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RecentScoreTrendBars(
  quizzes: List<QuizResult>,
  modifier: Modifier = Modifier,
) {
  val highColor = MaterialTheme.colorScheme.secondary
  val midColor = MaterialTheme.colorScheme.primary
  val lowColor = MaterialTheme.colorScheme.tertiary
  val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Canvas(
      modifier = Modifier.fillMaxWidth().height(72.dp),
    ) {
      val count = quizzes.size.coerceAtLeast(1)
      val slotWidth = size.width / count
      val barWidth = (slotWidth * 0.56f).coerceIn(14.dp.toPx(), 42.dp.toPx())
      val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

      quizzes.forEachIndexed { idx, quiz ->
        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
        val pct = (quiz.scorePercent.toFloat() / 100f).coerceIn(0.08f, 1f)
        val barHeight = size.height * pct
        val top = size.height - barHeight
        val barColor =
          when {
            quiz.scorePercent >= 80L -> highColor
            quiz.scorePercent >= 55L -> midColor
            else -> lowColor
          }

        drawRoundRect(
          color = trackColor,
          topLeft = Offset(left, 0f),
          size = Size(barWidth, size.height),
          cornerRadius = radius,
        )
        drawRoundRect(
          color = barColor,
          topLeft = Offset(left, top),
          size = Size(barWidth, barHeight),
          cornerRadius = radius,
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      quizzes.forEach { quiz ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "${quiz.scorePercent}%",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
          Text(
            text = quiz.topic.ifBlank { quiz.subject },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
